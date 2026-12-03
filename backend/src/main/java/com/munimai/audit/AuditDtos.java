package com.munimai.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.munimai.confirmation.ConfirmationStatus;
import com.munimai.inbound.InboundStatus;
import com.munimai.inbound.MessageType;
import com.munimai.ledger.LedgerDirection;
import com.munimai.ledger.LedgerDtos;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AuditDtos {

    private AuditDtos() {
    }

    public record AuditEventView(
            Long id,
            String entityType,
            Long entityId,
            String action,
            String actor,
            JsonNode details,
            Instant createdAt
    ) {
    }

    public record MessageConfirmationView(
            Long id,
            String token,
            ConfirmationStatus status,
            String reason,
            Long contactId,
            BigDecimal proposedAmount,
            LedgerDirection proposedDirection,
            String proposedCategory,
            Instant createdAt,
            Instant resolvedAt,
            String resolvedBy,
            Long resultingEntryId
    ) {
    }

    public record MessageAuditView(
            Long id,
            String externalId,
            String senderId,
            String senderName,
            MessageType messageType,
            String provider,
            InboundStatus status,
            String replyText,
            String errorMessage,
            Instant receivedAt,
            Instant processedAt,
            String transcript,
            String transcriptEngine,
            Double transcriptConfidence,
            MessageConfirmationView confirmation,
            List<LedgerDtos.LedgerEntryView> ledgerEntries,
            List<AuditEventView> events
    ) {
    }
}
