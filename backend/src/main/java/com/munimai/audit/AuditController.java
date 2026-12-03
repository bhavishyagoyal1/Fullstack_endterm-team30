package com.munimai.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munimai.common.NotFoundException;
import com.munimai.confirmation.PendingConfirmation;
import com.munimai.confirmation.PendingConfirmationRepository;
import com.munimai.inbound.InboundMessage;
import com.munimai.inbound.InboundMessageRepository;
import com.munimai.inbound.Transcript;
import com.munimai.inbound.TranscriptRepository;
import com.munimai.ledger.LedgerService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;
    private final InboundMessageRepository inboundMessageRepository;
    private final TranscriptRepository transcriptRepository;
    private final PendingConfirmationRepository confirmationRepository;
    private final LedgerService ledgerService;
    private final ObjectMapper objectMapper;

    @GetMapping("/events")
    public List<AuditDtos.AuditEventView> events(@RequestParam(required = false) String entityType) {
        return auditService.recent(entityType).stream().map(this::toView).toList();
    }

    @GetMapping("/messages")
    public List<AuditDtos.MessageAuditView> messages() {
        return inboundMessageRepository.findTop100ByOrderByReceivedAtDesc().stream()
                .map(this::toView)
                .toList();
    }

    @GetMapping("/messages/{id}")
    public AuditDtos.MessageAuditView message(@PathVariable Long id) {
        InboundMessage message = inboundMessageRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Inbound message", id));
        return toView(message);
    }

    private AuditDtos.MessageAuditView toView(InboundMessage message) {
        Transcript transcript = transcriptRepository.findByInboundMessageId(message.getId()).orElse(null);
        AuditDtos.MessageConfirmationView confirmation = confirmationRepository
                .findByInboundMessageId(message.getId())
                .map(this::toView)
                .orElse(null);
        return new AuditDtos.MessageAuditView(
                message.getId(),
                message.getExternalId(),
                message.getSenderId(),
                message.getSenderName(),
                message.getMessageType(),
                message.getProvider(),
                message.getStatus(),
                message.getReplyText(),
                message.getErrorMessage(),
                message.getReceivedAt(),
                message.getProcessedAt(),
                transcript == null ? null : transcript.getText(),
                transcript == null ? null : transcript.getEngine(),
                transcript == null ? null : transcript.getConfidence(),
                confirmation,
                ledgerService.entriesForMessage(message.getId()),
                auditService.eventsFor(AuditService.MESSAGE, message.getId()).stream().map(this::toView).toList()
        );
    }

    private AuditDtos.MessageConfirmationView toView(PendingConfirmation confirmation) {
        return new AuditDtos.MessageConfirmationView(
                confirmation.getId(),
                confirmation.getToken(),
                confirmation.getStatus(),
                confirmation.getReason(),
                confirmation.getContactId(),
                confirmation.getProposedAmount(),
                confirmation.getProposedDirection(),
                confirmation.getProposedCategory(),
                confirmation.getCreatedAt(),
                confirmation.getResolvedAt(),
                confirmation.getResolvedBy(),
                confirmation.getResultingEntryId()
        );
    }

    private AuditDtos.AuditEventView toView(AuditEvent event) {
        return new AuditDtos.AuditEventView(
                event.getId(),
                event.getEntityType(),
                event.getEntityId(),
                event.getAction(),
                event.getActor(),
                parse(event.getDetails()),
                event.getCreatedAt()
        );
    }

    private JsonNode parse(String json) {
        try {
            return json == null || json.isBlank() ? null : objectMapper.readTree(json);
        } catch (Exception exception) {
            return null;
        }
    }
}
