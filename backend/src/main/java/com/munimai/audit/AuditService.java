package com.munimai.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    public static final String MESSAGE = "MESSAGE";
    public static final String CONFIRMATION = "CONFIRMATION";
    public static final String LEDGER_ENTRY = "LEDGER_ENTRY";

    private final AuditEventRepository auditEventRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void record(String entityType, Long entityId, String action, String actor, Map<String, Object> details) {
        AuditEvent event = new AuditEvent();
        event.setEntityType(entityType);
        event.setEntityId(entityId);
        event.setAction(action);
        event.setActor(actor == null || actor.isBlank() ? "system" : actor);
        event.setDetails(serialize(details));
        auditEventRepository.save(event);
    }

    @Transactional(readOnly = true)
    public java.util.List<AuditEvent> eventsFor(String entityType, Long entityId) {
        return auditEventRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(entityType, entityId);
    }

    @Transactional(readOnly = true)
    public java.util.List<AuditEvent> recent(String entityType) {
        return entityType == null || entityType.isBlank()
                ? auditEventRepository.findTop200ByOrderByCreatedAtDesc()
                : auditEventRepository.findTop200ByEntityTypeOrderByCreatedAtDesc(entityType);
    }

    private String serialize(Map<String, Object> details) {
        try {
            return objectMapper.writeValueAsString(details == null ? Map.of() : details);
        } catch (JsonProcessingException exception) {
            log.warn("Could not serialize audit details", exception);
            return "{}";
        }
    }
}
