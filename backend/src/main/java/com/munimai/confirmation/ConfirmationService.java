package com.munimai.confirmation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munimai.audit.AuditService;
import com.munimai.common.BadRequestException;
import com.munimai.common.ConflictException;
import com.munimai.common.NotFoundException;
import com.munimai.common.TextNormalizer;
import com.munimai.contact.Contact;
import com.munimai.contact.ContactService;
import com.munimai.inbound.InboundMessage;
import com.munimai.inbound.InboundMessageRepository;
import com.munimai.inbound.InboundStatus;
import com.munimai.inbound.Transcript;
import com.munimai.inbound.TranscriptRepository;
import com.munimai.intent.ParsedIntent;
import com.munimai.ledger.LedgerDirection;
import com.munimai.ledger.LedgerEntry;
import com.munimai.ledger.LedgerService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ConfirmationService {

    private final PendingConfirmationRepository confirmationRepository;
    private final InboundMessageRepository inboundMessageRepository;
    private final TranscriptRepository transcriptRepository;
    private final ContactService contactService;
    private final LedgerService ledgerService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Value("${munimai.confirmation.ttl-minutes:1440}")
    private long ttlMinutes;

    @Transactional
    public PendingConfirmation createPending(
            InboundMessage message,
            ParsedIntent intent,
            ContactService.ContactMatch match,
            String reason
    ) {
        PendingConfirmation confirmation = new PendingConfirmation();
        confirmation.setToken(UUID.randomUUID().toString());
        confirmation.setInboundMessageId(message.getId());
        confirmation.setContactId(match.contact() == null ? null : match.contact().getId());
        confirmation.setProposedContactName(match.contact() != null
                ? match.contact().getName()
                : intent.contactName());
        confirmation.setProposedAmount(intent.amount());
        confirmation.setProposedDirection(intent.direction());
        confirmation.setProposedCategory(intent.category());
        confirmation.setNote(intent.note());
        confirmation.setReason(reason == null || reason.isBlank() ? "Confirmation required" : reason);
        confirmation.setStatus(ConfirmationStatus.PENDING);
        confirmation.setCreatedAt(Instant.now());
        confirmation.setExpiresAt(Instant.now().plusSeconds(ttlMinutes * 60));
        confirmation.setIntentJson(writeJson(intent));
        confirmation.setContactCandidates(writeJson(match.candidates().stream()
                .map(contact -> new ConfirmationDtos.ContactOption(contact.getId(), contact.getName()))
                .toList()));
        PendingConfirmation saved = confirmationRepository.save(confirmation);

        Map<String, Object> details = new HashMap<>();
        details.put("reason", saved.getReason());
        details.put("proposedAmount", saved.getProposedAmount());
        details.put("proposedDirection", saved.getProposedDirection());
        details.put("contactId", saved.getContactId());
        auditService.record(AuditService.CONFIRMATION, saved.getId(), "CONFIRMATION_REQUIRED",
                "webhook", details);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ConfirmationDtos.ConfirmationView> list(ConfirmationStatus status) {
        List<PendingConfirmation> confirmations = status == null
                ? confirmationRepository.findByOrderByCreatedAtDesc()
                : confirmationRepository.findByStatusOrderByCreatedAtDesc(status);
        return confirmations.stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public ConfirmationDtos.ConfirmationView view(String token) {
        return toView(getByToken(token));
    }

    @Transactional
    public ConfirmationDtos.ConfirmResponse confirm(String token, ConfirmationDtos.ConfirmRequest request) {
        PendingConfirmation pending = getByToken(token);
        if (pending.getStatus() != ConfirmationStatus.PENDING) {
            throw new ConflictException("CONFIRMATION_NOT_PENDING",
                    "Confirmation is already " + pending.getStatus().name().toLowerCase());
        }
        if (pending.getExpiresAt().isBefore(Instant.now())) {
            throw new ConflictException("CONFIRMATION_EXPIRED", "This confirmation has expired");
        }

        Contact contact = resolveContact(pending, request);
        BigDecimal amount = request.amount() != null ? request.amount() : pending.getProposedAmount();
        LedgerDirection direction = request.direction() != null
                ? request.direction() : pending.getProposedDirection();
        if (amount == null || amount.signum() <= 0) {
            throw new BadRequestException("A positive amount is required before posting");
        }
        if (direction == null) {
            throw new BadRequestException("Direction (DEBIT or CREDIT) is required before posting");
        }
        String category = request.category() != null && !request.category().isBlank()
                ? request.category().trim()
                : pending.getProposedCategory();
        String note = request.note() != null && !request.note().isBlank()
                ? request.note().trim() : pending.getNote();
        String actor = TextNormalizer.actor();

        LedgerEntry entry = ledgerService.postEntry(
                contact.getId(),
                pending.getInboundMessageId(),
                pending.getId(),
                amount,
                direction,
                category,
                note,
                actor,
                Instant.now()
        );

        pending.setContactId(contact.getId());
        pending.setStatus(ConfirmationStatus.CONFIRMED);
        pending.setResolvedAt(Instant.now());
        pending.setResolvedBy(actor);
        pending.setResultingEntryId(entry.getId());
        confirmationRepository.save(pending);

        InboundMessage message = inboundMessageRepository.findById(pending.getInboundMessageId())
                .orElseThrow(() -> new NotFoundException("Inbound message", pending.getInboundMessageId()));
        message.setStatus(InboundStatus.POSTED);
        message.setProcessedAt(Instant.now());
        message.setReplyText("Entry posted: " + direction + " ₹"
                + amount.stripTrailingZeros().toPlainString() + " for " + contact.getName() + ".");
        inboundMessageRepository.save(message);

        Map<String, Object> details = new HashMap<>();
        details.put("confirmationToken", pending.getToken());
        details.put("ledgerEntryId", entry.getId());
        details.put("contactId", contact.getId());
        details.put("amount", amount);
        details.put("direction", direction);
        auditService.record(AuditService.CONFIRMATION, pending.getId(), "CONFIRMATION_CONFIRMED",
                actor, details);
        auditService.record(AuditService.MESSAGE, message.getId(), "MESSAGE_POSTED",
                actor, details);

        return new ConfirmationDtos.ConfirmResponse(
                "CONFIRMED",
                ledgerService.toView(entry, contact.getName()),
                "Ledger entry posted successfully"
        );
    }

    @Transactional
    public ConfirmationDtos.RejectResponse reject(String token, ConfirmationDtos.RejectRequest request) {
        PendingConfirmation pending = getByToken(token);
        if (pending.getStatus() != ConfirmationStatus.PENDING) {
            throw new ConflictException("CONFIRMATION_NOT_PENDING",
                    "Confirmation is already " + pending.getStatus().name().toLowerCase());
        }
        String actor = TextNormalizer.actor();
        String reason = request == null || request.reason() == null || request.reason().isBlank()
                ? "Rejected by shop owner" : request.reason().trim();
        pending.setStatus(ConfirmationStatus.REJECTED);
        pending.setResolvedAt(Instant.now());
        pending.setResolvedBy(actor);
        confirmationRepository.save(pending);

        InboundMessage message = inboundMessageRepository.findById(pending.getInboundMessageId())
                .orElseThrow(() -> new NotFoundException("Inbound message", pending.getInboundMessageId()));
        message.setStatus(InboundStatus.REJECTED);
        message.setProcessedAt(Instant.now());
        message.setReplyText("Entry rejected: " + reason);
        inboundMessageRepository.save(message);

        auditService.record(AuditService.CONFIRMATION, pending.getId(), "CONFIRMATION_REJECTED",
                actor, Map.of("reason", reason));
        auditService.record(AuditService.MESSAGE, message.getId(), "MESSAGE_REJECTED",
                actor, Map.of("reason", reason));
        return new ConfirmationDtos.RejectResponse("REJECTED", "Confirmation rejected; no ledger entry was written");
    }

    @Transactional(readOnly = true)
    public PendingConfirmation getByToken(String token) {
        return confirmationRepository.findByToken(token)
                .orElseThrow(() -> new NotFoundException("Confirmation", token));
    }

    private Contact resolveContact(PendingConfirmation pending, ConfirmationDtos.ConfirmRequest request) {
        if (request.contactId() != null) {
            return contactService.findById(request.contactId());
        }
        if (pending.getContactId() != null) {
            return contactService.findById(pending.getContactId());
        }
        String name = request.contactName() != null && !request.contactName().isBlank()
                ? request.contactName() : pending.getProposedContactName();
        if (name == null || name.isBlank()) {
            throw new BadRequestException("Choose a contact or provide a contact name before posting");
        }
        return contactService.findOrCreate(name, null, null);
    }

    private ConfirmationDtos.ConfirmationView toView(PendingConfirmation pending) {
        String transcript = transcriptRepository.findByInboundMessageId(pending.getInboundMessageId())
                .map(Transcript::getText)
                .orElse(null);
        InboundMessage message = inboundMessageRepository.findById(pending.getInboundMessageId()).orElse(null);
        List<ConfirmationDtos.ContactOption> candidates = readCandidates(pending.getContactCandidates());
        JsonNode intent = readJson(pending.getIntentJson());
        boolean expired = pending.getStatus() == ConfirmationStatus.PENDING
                && pending.getExpiresAt() != null
                && pending.getExpiresAt().isBefore(Instant.now());
        return new ConfirmationDtos.ConfirmationView(
                pending.getToken(),
                pending.getStatus(),
                pending.getInboundMessageId(),
                message == null ? null : message.getSenderId(),
                transcript,
                pending.getReason(),
                pending.getContactId(),
                pending.getProposedContactName(),
                pending.getProposedAmount(),
                pending.getProposedDirection(),
                pending.getProposedCategory(),
                pending.getNote(),
                candidates,
                intent,
                pending.getCreatedAt(),
                pending.getExpiresAt(),
                expired,
                pending.getResolvedAt(),
                pending.getResolvedBy(),
                pending.getResultingEntryId()
        );
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            return "null";
        }
    }

    private JsonNode readJson(String value) {
        try {
            return value == null ? null : objectMapper.readTree(value);
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    private List<ConfirmationDtos.ContactOption> readCandidates(String value) {
        try {
            if (value == null || value.isBlank()) {
                return List.of();
            }
            return objectMapper.readValue(value,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, ConfirmationDtos.ContactOption.class));
        } catch (JsonProcessingException exception) {
            return List.of();
        }
    }
}
