package com.munimai.contact;

import com.munimai.audit.AuditService;
import com.munimai.common.TextNormalizer;
import com.munimai.ledger.LedgerDtos;
import com.munimai.ledger.LedgerService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/contacts")
@RequiredArgsConstructor
public class ContactController {

    private final ContactService contactService;
    private final LedgerService ledgerService;
    private final AuditService auditService;

    @GetMapping
    public List<ContactDtos.ContactView> list() {
        return contactService.listActive().stream().map(ledgerService::contactView).toList();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    public ContactDtos.ContactView create(@Valid @RequestBody ContactDtos.ContactRequest request) {
        Contact contact = contactService.create(request.name(), request.phoneNumber(), request.notes());
        auditService.record(AuditService.LEDGER_ENTRY, contact.getId(), "CONTACT_CREATED",
                TextNormalizer.actor(), Map.of("name", contact.getName()));
        return ledgerService.contactView(contact);
    }

    @GetMapping("/{id}")
    public ContactDtos.ContactView get(@PathVariable Long id) {
        return ledgerService.contactView(contactService.findById(id));
    }

    @GetMapping("/{id}/ledger")
    public LedgerDtos.ContactLedgerView ledger(@PathVariable Long id) {
        return ledgerService.contactLedger(id);
    }
}
