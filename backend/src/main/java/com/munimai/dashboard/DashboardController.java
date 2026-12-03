package com.munimai.dashboard;

import com.munimai.confirmation.ConfirmationDtos;
import com.munimai.confirmation.ConfirmationService;
import com.munimai.confirmation.ConfirmationStatus;
import com.munimai.contact.ContactDtos;
import com.munimai.contact.ContactService;
import com.munimai.inbound.InboundMessageRepository;
import com.munimai.inbound.InboundStatus;
import com.munimai.ledger.LedgerDtos;
import com.munimai.ledger.LedgerService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DashboardController {

    private final ContactService contactService;
    private final LedgerService ledgerService;
    private final ConfirmationService confirmationService;
    private final InboundMessageRepository inboundMessageRepository;

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "application", "Munim AI",
                "time", Instant.now()
        );
    }

    @GetMapping("/api/dashboard")
    public DashboardView dashboard() {
        List<ContactDtos.ContactView> contacts = contactService.listActive().stream()
                .map(ledgerService::contactView)
                .toList();
        List<ConfirmationDtos.ConfirmationView> pending =
                confirmationService.list(ConfirmationStatus.PENDING);
        return new DashboardView(
                ledgerService.summary(),
                contacts.size(),
                pending.size(),
                inboundMessageRepository.countByStatus(InboundStatus.POSTED),
                inboundMessageRepository.countByStatus(InboundStatus.PENDING_CONFIRMATION),
                inboundMessageRepository.countByStatus(InboundStatus.FAILED),
                contacts,
                pending,
                ledgerService.recentEntries()
        );
    }

    public record DashboardView(
            LedgerDtos.LedgerSummary summary,
            long contactCount,
            long pendingConfirmationCount,
            long postedMessageCount,
            long awaitingConfirmationMessageCount,
            long failedMessageCount,
            List<ContactDtos.ContactView> contacts,
            List<ConfirmationDtos.ConfirmationView> pendingConfirmations,
            List<LedgerDtos.LedgerEntryView> recentEntries
    ) {
    }
}
