package com.munimai.audit;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    List<AuditEvent> findByEntityTypeAndEntityIdOrderByCreatedAtAsc(String entityType, Long entityId);

    List<AuditEvent> findTop200ByOrderByCreatedAtDesc();

    List<AuditEvent> findTop200ByEntityTypeOrderByCreatedAtDesc(String entityType);
}
