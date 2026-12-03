package com.munimai.ledger;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ledger")
@RequiredArgsConstructor
public class LedgerController {

    private final LedgerService ledgerService;

    @GetMapping
    public Object list(@RequestParam(required = false) Long contactId) {
        if (contactId != null) {
            return ledgerService.contactLedger(contactId);
        }
        return ledgerService.recentEntries();
    }

    @GetMapping("/summary")
    public LedgerDtos.LedgerSummary summary() {
        return ledgerService.summary();
    }

    @GetMapping("/{id}")
    public LedgerDtos.LedgerEntryView get(@PathVariable Long id) {
        return ledgerService.findEntry(id);
    }

    @PostMapping("/{id}/reverse")
    public LedgerDtos.ReverseResponse reverse(
            @PathVariable Long id,
            @RequestBody(required = false) LedgerDtos.ReverseRequest request
    ) {
        return ledgerService.reverse(id, request == null ? null : request.reason());
    }
}
