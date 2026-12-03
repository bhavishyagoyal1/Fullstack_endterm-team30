package com.munimai.confirmation;

import com.munimai.ledger.LedgerDirection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "pending_confirmations",
        uniqueConstraints = @UniqueConstraint(name = "uk_pending_confirmations_token", columnNames = "token")
)
public class PendingConfirmation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "token", nullable = false, length = 64)
    private String token;

    @Column(name = "inbound_message_id", nullable = false)
    private Long inboundMessageId;

    @Column(name = "contact_id")
    private Long contactId;

    @Lob
    @Column(name = "intent_json")
    private String intentJson;

    @Lob
    @Column(name = "contact_candidates")
    private String contactCandidates;

    @Column(name = "proposed_contact_name", length = 160)
    private String proposedContactName;

    @Column(name = "proposed_amount", precision = 19, scale = 2)
    private BigDecimal proposedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_direction", length = 20)
    private LedgerDirection proposedDirection;

    @Column(name = "proposed_category", length = 80)
    private String proposedCategory;

    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "reason", nullable = false, length = 2000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ConfirmationStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by", length = 120)
    private String resolvedBy;

    @Column(name = "resulting_entry_id")
    private Long resultingEntryId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (status == null) {
            status = ConfirmationStatus.PENDING;
        }
    }
}
