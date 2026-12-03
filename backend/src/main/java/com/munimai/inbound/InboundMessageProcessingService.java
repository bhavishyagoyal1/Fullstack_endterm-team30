package com.munimai.inbound;

import com.munimai.audit.AuditService;
import com.munimai.common.ApiException;
import com.munimai.common.BadRequestException;
import com.munimai.common.TextNormalizer;
import com.munimai.confirmation.ConfirmationService;
import com.munimai.confirmation.PendingConfirmation;
import com.munimai.confirmation.PendingConfirmationRepository;
import com.munimai.contact.Contact;
import com.munimai.contact.ContactService;
import com.munimai.inbound.adapter.NormalizedInboundMessage;
import com.munimai.inbound.web.WebhookDtos;
import com.munimai.intent.IntentAction;
import com.munimai.intent.IntentExtractionService;
import com.munimai.intent.ParsedIntent;
import com.munimai.ledger.LedgerEntry;
import com.munimai.ledger.LedgerService;
import com.munimai.media.AudioInput;
import com.munimai.media.TranscriptionResult;
import com.munimai.media.WhisperAdapter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class InboundMessageProcessingService {

    private final InboundMessageRepository inboundMessageRepository;
    private final TranscriptRepository transcriptRepository;
    private final PendingConfirmationRepository confirmationRepository;
    private final WhisperAdapter whisperAdapter;
    private final IntentExtractionService intentExtractionService;
    private final ContactService contactService;
    private final ConfirmationService confirmationService;
    private final LedgerService ledgerService;
    private final AuditService auditService;

    @Value("${munimai.intent.confidence-threshold:0.70}")
    private double confidenceThreshold;

    @Transactional
    public WebhookDtos.WebhookResult handle(NormalizedInboundMessage normalized) {
        Optional<InboundMessage> existingOptional = inboundMessageRepository.findByExternalId(normalized.externalId());
        if (existingOptional.isPresent()) {
            InboundMessage existing = existingOptional.get();
            Optional<PendingConfirmation> confirmation =
                    confirmationRepository.findByInboundMessageId(existing.getId());
            Long ledgerEntryId = ledgerService.entriesForMessage(existing.getId()).stream()
                    .findFirst().map(entry -> entry.id()).orElse(null);
            auditService.record(AuditService.MESSAGE, existing.getId(), "DUPLICATE_IGNORED", "webhook",
                    Map.of("externalId", normalized.externalId()));
            return new WebhookDtos.WebhookResult(
                    normalized.externalId(),
                    "DUPLICATE",
                    true,
                    existing.getId(),
                    existing.getStatus().name(),
                    confirmation.map(PendingConfirmation::getToken).orElse(null),
                    ledgerEntryId,
                    "Duplicate message ignored; the original message has already been processed."
            );
        }

        InboundMessage message = new InboundMessage();
        message.setExternalId(normalized.externalId());
        message.setSenderId(normalized.senderId());
        message.setSenderName(normalized.senderName());
        message.setMessageType(normalized.type());
        message.setProvider(normalized.provider());
        message.setRawPayload(normalized.rawPayload());
        message.setMediaId(normalized.mediaId());
        message.setMediaUrl(normalized.mediaUrl());
        message.setReceivedAt(normalized.receivedAt());
        message.setStatus(InboundStatus.RECEIVED);
        message = inboundMessageRepository.save(message);

        Map<String, Object> received = new HashMap<>();
        received.put("externalId", normalized.externalId());
        received.put("senderId", normalized.senderId());
        received.put("type", normalized.type());
        auditService.record(AuditService.MESSAGE, message.getId(), "MESSAGE_RECEIVED", "webhook", received);

        try {
            return process(message, normalized);
        } catch (ApiException exception) {
            markFailed(message, exception.getMessage());
            return failed(normalized.externalId(), message.getId(), exception.getMessage());
        } catch (Exception exception) {
            log.error("Failed to process inbound message {}", normalized.externalId(), exception);
            markFailed(message, "Unexpected processing error: " + exception.getClass().getSimpleName());
            return failed(normalized.externalId(), message.getId(), "Unexpected processing error");
        }
    }

    private WebhookDtos.WebhookResult process(InboundMessage message, NormalizedInboundMessage normalized) {
        TranscriptionResult transcription;
        if (normalized.type() == MessageType.AUDIO) {
            transcription = whisperAdapter.transcribe(new AudioInput(
                    normalized.mediaId(),
                    normalized.mediaUrl(),
                    normalized.fixtureTranscript(),
                    normalized.language()
            ));
        } else {
            transcription = new TranscriptionResult(
                    normalized.text(),
                    normalized.language() == null ? "auto" : normalized.language(),
                    0.99,
                    "text-input"
            );
        }
        if (transcription.text() == null || transcription.text().isBlank()) {
            throw new BadRequestException("EMPTY_TRANSCRIPT", "No transcript or text was supplied");
        }

        Transcript transcript = new Transcript();
        transcript.setInboundMessageId(message.getId());
        transcript.setText(transcription.text());
        transcript.setLanguage(transcription.language() == null ? "auto" : transcription.language());
        transcript.setConfidence(transcription.confidence());
        transcript.setEngine(transcription.engine());
        transcript = transcriptRepository.save(transcript);

        message.setStatus(InboundStatus.TRANSCRIBED);
        inboundMessageRepository.save(message);
        auditService.record(AuditService.MESSAGE, message.getId(), "TRANSCRIBED", "webhook",
                Map.of("engine", transcript.getEngine(), "language", transcript.getLanguage(),
                        "confidence", transcript.getConfidence()));

        ParsedIntent intent = intentExtractionService.extract(transcript.getText());
        Map<String, Object> intentDetails = new HashMap<>();
        intentDetails.put("action", intent.action());
        intentDetails.put("contactName", intent.contactName());
        intentDetails.put("amount", intent.amount());
        intentDetails.put("direction", intent.direction());
        intentDetails.put("category", intent.category());
        intentDetails.put("confidence", intent.confidence());
        intentDetails.put("amountCandidates", intent.amountCandidates());
        intentDetails.put("ambiguities", intent.ambiguities());
        intentDetails.put("engine", intent.engine());
        auditService.record(AuditService.MESSAGE, message.getId(), "INTENT_EXTRACTED", "webhook", intentDetails);

        if (intent.action() == IntentAction.QUERY_BALANCE) {
            return answerBalanceQuery(message, intent);
        }
        if (intent.action() == IntentAction.UNKNOWN) {
            throw new BadRequestException("UNKNOWN_INTENT", "Could not understand the voice note");
        }
        return recordLedgerIntent(message, intent);
    }

    private WebhookDtos.WebhookResult answerBalanceQuery(InboundMessage message, ParsedIntent intent) {
        ContactService.ContactMatch match = contactService.resolve(intent.contactName());
        String reply;
        if (match.matched()) {
            BigDecimal balance = ledgerService.balanceForContact(match.contact().getId());
            String meaning = balance.signum() > 0 ? "Customer owes shop"
                    : balance.signum() < 0 ? "Shop owes customer" : "Settled";
            reply = match.contact().getName() + " balance: ₹"
                    + balance.stripTrailingZeros().toPlainString() + " (" + meaning + ")";
        } else if (match.ambiguous()) {
            reply = match.note() + ". Please specify the exact contact.";
        } else {
            reply = "Contact not found for '" + intent.contactName() + "'.";
        }

        message.setStatus(InboundStatus.QUERY_ANSWERED);
        message.setProcessedAt(Instant.now());
        message.setReplyText(reply);
        inboundMessageRepository.save(message);
        auditService.record(AuditService.MESSAGE, message.getId(), "QUERY_ANSWERED", "webhook",
                Map.of("reply", reply, "contactId", match.contact() == null ? "" : match.contact().getId()));
        return new WebhookDtos.WebhookResult(
                message.getExternalId(), "QUERY_ANSWERED", false, message.getId(),
                null, null, null, reply
        );
    }

    private WebhookDtos.WebhookResult recordLedgerIntent(InboundMessage message, ParsedIntent intent) {
        ContactService.ContactMatch match = contactService.resolve(intent.contactName());
        LinkedHashSet<String> reasons = new LinkedHashSet<>(intent.ambiguities());
        if (match.ambiguous()) {
            reasons.add(match.note());
        } else if (match.contact() == null) {
            reasons.add("No existing contact matched '" + intent.contactName()
                    + "'. Confirmation will create the contact before posting.");
        }
        if (intent.confidence() < confidenceThreshold) {
            reasons.add("Extraction confidence " + Math.round(intent.confidence() * 100)
                    + "% is below the auto-post threshold of " + Math.round(confidenceThreshold * 100) + "%");
        }
        if (!match.matched() && match.candidates().size() > 1) {
            reasons.add("Choose one of: " + TextNormalizer.joinNames(
                    match.candidates().stream().map(Contact::getName).toList()));
        }

        if (reasons.isEmpty() && match.matched()) {
            LedgerEntry entry = ledgerService.postEntry(
                    match.contact().getId(),
                    message.getId(),
                    null,
                    intent.amount(),
                    intent.direction(),
                    intent.category(),
                    intent.note(),
                    "webhook",
                    message.getReceivedAt()
            );
            message.setStatus(InboundStatus.POSTED);
            message.setProcessedAt(Instant.now());
            message.setReplyText("Entry posted: " + intent.direction() + " ₹"
                    + intent.amount().stripTrailingZeros().toPlainString()
                    + " for " + match.contact().getName() + ".");
            inboundMessageRepository.save(message);
            auditService.record(AuditService.MESSAGE, message.getId(), "MESSAGE_POSTED", "webhook",
                    Map.of("ledgerEntryId", entry.getId(), "contactId", match.contact().getId()));
            return new WebhookDtos.WebhookResult(
                    message.getExternalId(), "POSTED", false, message.getId(),
                    null, null, entry.getId(), message.getReplyText()
            );
        }

        String reason = String.join("; ", reasons);
        PendingConfirmation confirmation = confirmationService.createPending(message, intent, match, reason);
        message.setStatus(InboundStatus.PENDING_CONFIRMATION);
        message.setProcessedAt(Instant.now());
        message.setReplyText("Please confirm: ₹"
                + (intent.amount() == null ? "amount" : intent.amount().stripTrailingZeros().toPlainString())
                + " " + (intent.direction() == null ? "direction" : intent.direction())
                + " for " + (intent.contactName() == null ? "contact" : intent.contactName())
                + ". Reason: " + reason);
        inboundMessageRepository.save(message);
        auditService.record(AuditService.MESSAGE, message.getId(), "CONFIRMATION_REQUIRED", "webhook",
                Map.of("confirmationToken", confirmation.getToken(), "reason", reason));
        return new WebhookDtos.WebhookResult(
                message.getExternalId(), "PENDING_CONFIRMATION", false, message.getId(),
                null, confirmation.getToken(), null, message.getReplyText()
        );
    }

    private void markFailed(InboundMessage message, String error) {
        message.setStatus(InboundStatus.FAILED);
        message.setProcessedAt(Instant.now());
        message.setErrorMessage(error != null && error.length() > 990 ? error.substring(0, 990) : error);
        message.setReplyText("Could not process this message. Please try again or send a clearer note.");
        inboundMessageRepository.save(message);
        auditService.record(AuditService.MESSAGE, message.getId(), "MESSAGE_FAILED", "webhook",
                Map.of("error", error == null ? "unknown" : error));
    }

    private WebhookDtos.WebhookResult failed(String messageId, Long inboundMessageId, String error) {
        return new WebhookDtos.WebhookResult(
                messageId, "FAILED", false, inboundMessageId, null, null, null,
                error == null ? "Message processing failed" : error
        );
    }
}
