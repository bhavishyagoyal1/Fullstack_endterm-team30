package com.munimai.confirmation;

import com.fasterxml.jackson.databind.JsonNode;
import com.munimai.ledger.LedgerDirection;
import com.munimai.ledger.LedgerDtos;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ConfirmationDtos {

    private ConfirmationDtos() {
    }

    public record ContactOption(Long id, String name) {
    }

    public record ConfirmationView(
            String token,
            ConfirmationStatus status,
            Long inboundMessageId,
            String senderId,
            String transcript,
            String reason,
            Long proposedContactId,
            String proposedContactName,
            BigDecimal proposedAmount,
            LedgerDirection proposedDirection,
            String proposedCategory,
            String note,
            List<ContactOption> contactCandidates,
            JsonNode parsedIntent,
            Instant createdAt,
            Instant expiresAt,
            boolean expired,
            Instant resolvedAt,
            String resolvedBy,
            Long resultingEntryId
    ) {
    }

    public record ConfirmRequest(
            Long contactId,
            @Size(max = 160) String contactName,
            @DecimalMin(value = "0.01") BigDecimal amount,
            LedgerDirection direction,
            @Size(max = 80) String category,
            @Size(max = 1000) String note
    ) {
    }

    public record RejectRequest(@Size(max = 1000) String reason) {
    }

    public record ConfirmResponse(
            String status,
            LedgerDtos.LedgerEntryView ledgerEntry,
            String message
    ) {
    }

    public record RejectResponse(
            String status,
            String message
    ) {
    }
}
