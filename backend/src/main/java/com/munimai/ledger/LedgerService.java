package com.munimai.ledger;

import com.munimai.audit.AuditService;
import com.munimai.common.BadRequestException;
import com.munimai.common.ConflictException;
import com.munimai.common.NotFoundException;
import com.munimai.common.TextNormalizer;
import com.munimai.contact.Contact;
import com.munimai.contact.ContactDtos;
import com.munimai.contact.ContactService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;
    private final ContactService contactService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public ContactDtos.ContactView contactView(Contact contact) {
        List<LedgerEntry> entries = ledgerEntryRepository
                .findByContactIdOrderByOccurredAtDescIdDesc(contact.getId());
        BigDecimal balance = balanceOf(entries);
        Instant lastEntryAt = entries.isEmpty() ? null : entries.get(0).getOccurredAt();
        return LedgerDtos.contactView(contact, balance, lastEntryAt);
    }

    @Transactional(readOnly = true)
    public LedgerDtos.ContactLedgerView contactLedger(Long contactId) {
        Contact contact = contactService.findById(contactId);
        List<LedgerEntry> entries = ledgerEntryRepository
                .findByContactIdOrderByOccurredAtDescIdDesc(contactId);
        BigDecimal balance = balanceOf(entries);
        List<LedgerDtos.LedgerEntryView> views = entries.stream()
                .map(entry -> toView(entry, contact.getName()))
                .toList();
        return new LedgerDtos.ContactLedgerView(
                contactView(contact),
                balance,
                balance.signum() > 0 ? "Customer owes shop"
                        : balance.signum() < 0 ? "Shop owes customer" : "Settled",
                views
        );
    }

    @Transactional(readOnly = true)
    public LedgerDtos.LedgerEntryView findEntry(Long id) {
        LedgerEntry entry = getEntry(id);
        Contact contact = entry.getContactId() == null ? null : contactService.findById(entry.getContactId());
        return toView(entry, contact == null ? null : contact.getName());
    }

    @Transactional(readOnly = true)
    public List<LedgerDtos.LedgerEntryView> recentEntries() {
        Map<Long, String> names = new HashMap<>();
        return ledgerEntryRepository.findTop100ByOrderByOccurredAtDescIdDesc().stream()
                .map(entry -> {
                    String name = entry.getContactId() == null ? null
                            : names.computeIfAbsent(entry.getContactId(),
                                    id -> contactService.findById(id).getName());
                    return toView(entry, name);
                })
                .toList();
    }

    @Transactional
    public LedgerEntry postEntry(
            Long contactId,
            Long inboundMessageId,
            Long confirmationId,
            BigDecimal amount,
            LedgerDirection direction,
            String category,
            String narration,
            String occurredAtSource,
            Instant occurredAt
    ) {
        if (amount == null || amount.signum() <= 0) {
            throw new BadRequestException("Ledger amount must be greater than zero");
        }
        if (direction == null) {
            throw new BadRequestException("Ledger direction is required");
        }

        LedgerEntry entry = new LedgerEntry();
        entry.setContactId(contactId);
        entry.setInboundMessageId(inboundMessageId);
        entry.setConfirmationId(confirmationId);
        entry.setAmount(amount.setScale(2, java.math.RoundingMode.HALF_UP));
        entry.setDirection(direction);
        entry.setEntryType(LedgerEntryType.ORIGINAL);
        entry.setStatus(LedgerEntryStatus.POSTED);
        entry.setCategory(category == null || category.isBlank() ? "general" : category);
        entry.setNarration(narration);
        entry.setOccurredAt(occurredAt == null ? Instant.now() : occurredAt);
        entry.setCreatedBy(occurredAtSource == null || occurredAtSource.isBlank() ? "webhook" : occurredAtSource);
        LedgerEntry saved = ledgerEntryRepository.save(entry);

        Map<String, Object> details = new HashMap<>();
        details.put("amount", saved.getAmount());
        details.put("direction", saved.getDirection());
        details.put("category", saved.getCategory());
        details.put("contactId", contactId);
        details.put("inboundMessageId", inboundMessageId);
        details.put("confirmationId", confirmationId);
        auditService.record(AuditService.LEDGER_ENTRY, saved.getId(), "LEDGER_POSTED", saved.getCreatedBy(), details);
        return saved;
    }

    @Transactional
    public LedgerDtos.ReverseResponse reverse(Long entryId, String reason) {
        LedgerEntry original = getEntry(entryId);
        if (original.getEntryType() == LedgerEntryType.REVERSAL) {
            throw new ConflictException("REVERSAL_NOT_ALLOWED", "A compensating entry cannot itself be reversed");
        }
        if (original.getStatus() == LedgerEntryStatus.REVERSED) {
            throw new ConflictException("ALREADY_REVERSED", "This ledger entry has already been reversed");
        }
        if (ledgerEntryRepository.findByReversesEntryId(original.getId()).isPresent()) {
            throw new ConflictException("ALREADY_REVERSED", "A compensating entry already exists");
        }

        String actor = TextNormalizer.actor();
        String reversalReason = reason == null || reason.isBlank() ? "Manual undo" : reason.trim();

        LedgerEntry reversal = new LedgerEntry();
        reversal.setContactId(original.getContactId());
        reversal.setInboundMessageId(original.getInboundMessageId());
        reversal.setConfirmationId(original.getConfirmationId());
        reversal.setAmount(original.getAmount());
        reversal.setDirection(original.getDirection().opposite());
        reversal.setEntryType(LedgerEntryType.REVERSAL);
        reversal.setStatus(LedgerEntryStatus.POSTED);
        reversal.setCategory("reversal");
        reversal.setNarration("Compensating entry for #" + original.getId() + ": " + reversalReason);
        reversal.setReversesEntryId(original.getId());
        reversal.setOccurredAt(Instant.now());
        reversal.setCreatedBy(actor);
        LedgerEntry savedReversal = ledgerEntryRepository.save(reversal);

        original.setStatus(LedgerEntryStatus.REVERSED);
        original.setReversedByEntryId(savedReversal.getId());
        ledgerEntryRepository.save(original);

        Map<String, Object> reversalDetails = new HashMap<>();
        reversalDetails.put("originalEntryId", original.getId());
        reversalDetails.put("reversalEntryId", savedReversal.getId());
        reversalDetails.put("reason", reversalReason);
        reversalDetails.put("amount", original.getAmount());
        auditService.record(AuditService.LEDGER_ENTRY, original.getId(), "LEDGER_REVERSED", actor, reversalDetails);
        auditService.record(AuditService.LEDGER_ENTRY, savedReversal.getId(), "LEDGER_REVERSAL_POSTED", actor, reversalDetails);

        Contact contact = original.getContactId() == null ? null : contactService.findById(original.getContactId());
        String contactName = contact == null ? null : contact.getName();
        BigDecimal currentBalance = original.getContactId() == null
                ? BigDecimal.ZERO
                : balanceOf(ledgerEntryRepository.findByContactIdOrderByOccurredAtDescIdDesc(original.getContactId()));

        return new LedgerDtos.ReverseResponse(
                toView(original, contactName),
                toView(savedReversal, contactName),
                currentBalance
        );
    }

    @Transactional(readOnly = true)
    public LedgerDtos.LedgerSummary summary() {
        BigDecimal receivable = BigDecimal.ZERO;
        BigDecimal payable = BigDecimal.ZERO;
        for (Contact contact : contactService.listActive()) {
            BigDecimal balance = balanceOf(
                    ledgerEntryRepository.findByContactIdOrderByOccurredAtDescIdDesc(contact.getId()));
            if (balance.signum() > 0) {
                receivable = receivable.add(balance);
            } else if (balance.signum() < 0) {
                payable = payable.add(balance.negate());
            }
        }
        return new LedgerDtos.LedgerSummary(
                receivable,
                payable,
                ledgerEntryRepository.countByStatus(LedgerEntryStatus.POSTED),
                ledgerEntryRepository.countByStatus(LedgerEntryStatus.REVERSED)
        );
    }

    @Transactional(readOnly = true)
    public BigDecimal balanceForContact(Long contactId) {
        return balanceOf(ledgerEntryRepository.findByContactIdOrderByOccurredAtDescIdDesc(contactId));
    }

    @Transactional(readOnly = true)
    public List<LedgerDtos.LedgerEntryView> entriesForMessage(Long inboundMessageId) {
        return ledgerEntryRepository.findByInboundMessageIdOrderByOccurredAtDescIdDesc(inboundMessageId)
                .stream()
                .map(entry -> {
                    String name = entry.getContactId() == null ? null
                            : contactService.findById(entry.getContactId()).getName();
                    return toView(entry, name);
                })
                .toList();
    }

    public LedgerDtos.LedgerEntryView toView(LedgerEntry entry, String contactName) {
        return new LedgerDtos.LedgerEntryView(
                entry.getId(),
                entry.getContactId(),
                contactName,
                entry.getAmount(),
                entry.getDirection(),
                entry.signedImpact(),
                entry.getEntryType(),
                entry.getStatus(),
                entry.getCategory(),
                entry.getNarration(),
                entry.getReversesEntryId(),
                entry.getReversedByEntryId(),
                entry.getInboundMessageId(),
                entry.getConfirmationId(),
                entry.getOccurredAt(),
                entry.getCreatedAt(),
                entry.getCreatedBy()
        );
    }

    private LedgerEntry getEntry(Long id) {
        return ledgerEntryRepository.findById(id).orElseThrow(() -> new NotFoundException("Ledger entry", id));
    }

    private BigDecimal balanceOf(List<LedgerEntry> entries) {
        // Reversals are compensating POSTED rows. The original keeps its amount and
        // is flagged REVERSED, so every row must be summed for the reversal to net out.
        BigDecimal balance = BigDecimal.ZERO;
        for (LedgerEntry entry : entries) {
            balance = balance.add(entry.signedImpact());
        }
        return balance.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
