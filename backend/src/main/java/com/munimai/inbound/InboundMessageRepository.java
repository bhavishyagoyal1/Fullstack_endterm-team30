package com.munimai.inbound;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InboundMessageRepository extends JpaRepository<InboundMessage, Long> {

    Optional<InboundMessage> findByExternalId(String externalId);

    boolean existsByExternalId(String externalId);

    List<InboundMessage> findTop100ByOrderByReceivedAtDesc();

    long countByStatus(InboundStatus status);
}
