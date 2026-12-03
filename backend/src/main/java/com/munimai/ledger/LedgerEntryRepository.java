package com.munimai.ledger;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByContactIdOrderByOccurredAtDescIdDesc(Long contactId);

    List<LedgerEntry> findByInboundMessageIdOrderByOccurredAtDescIdDesc(Long inboundMessageId);

    List<LedgerEntry> findTop100ByOrderByOccurredAtDescIdDesc();

    Optional<LedgerEntry> findByReversesEntryId(Long reversesEntryId);

    long countByStatus(LedgerEntryStatus status);
}
