package com.munimai.confirmation;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PendingConfirmationRepository extends JpaRepository<PendingConfirmation, Long> {

    Optional<PendingConfirmation> findByToken(String token);

    Optional<PendingConfirmation> findByInboundMessageId(Long inboundMessageId);

    List<PendingConfirmation> findByStatusOrderByCreatedAtDesc(ConfirmationStatus status);

    List<PendingConfirmation> findByOrderByCreatedAtDesc();

    long countByStatus(ConfirmationStatus status);
}
