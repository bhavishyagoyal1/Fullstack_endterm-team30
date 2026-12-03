package com.munimai.ledger;

import com.munimai.contact.Contact;
import com.munimai.contact.ContactDtos;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class LedgerDtos {

    private LedgerDtos() {
    }

    public record LedgerEntryView(
            Long id,
            Long contactId,
            String contactName,
            BigDecimal amount,
            LedgerDirection direction,
            BigDecimal signedImpact,
            LedgerEntryType entryType,
            LedgerEntryStatus status,
            String category,
            String narration,
            Long reversesEntryId,
            Long reversedByEntryId,
            Long inboundMessageId,
            Long confirmationId,
            Instant occurredAt,
            Instant createdAt,
            String createdBy
    ) {
    }

    public record ContactLedgerView(
            ContactDtos.ContactView contact,
            BigDecimal balance,
            String balanceMeaning,
            List<LedgerEntryView> entries
    ) {
    }

    public record ReverseRequest(String reason) {
    }

    public record ReverseResponse(
            LedgerEntryView originalEntry,
            LedgerEntryView compensatingEntry,
            BigDecimal currentBalance
    ) {
    }

    public record LedgerSummary(
            BigDecimal totalReceivable,
            BigDecimal totalPayable,
            long postedEntries,
            long reversedEntries
    ) {
    }

    public static ContactDtos.ContactView contactView(
            Contact contact,
            BigDecimal balance,
            Instant lastEntryAt
    ) {
        String meaning;
        if (balance.signum() > 0) {
            meaning = "Customer owes shop";
        } else if (balance.signum() < 0) {
            meaning = "Shop owes customer";
        } else {
            meaning = "Settled";
        }
        return new ContactDtos.ContactView(
                contact.getId(),
                contact.getName(),
                contact.getPhoneNumber(),
                contact.getNotes(),
                balance,
                meaning,
                lastEntryAt,
                contact.isArchived(),
                contact.getCreatedAt()
        );
    }
}
