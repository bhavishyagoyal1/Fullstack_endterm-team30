package com.munimai.inbound;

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
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "inbound_messages",
        uniqueConstraints = @UniqueConstraint(name = "uk_inbound_messages_external_id", columnNames = "external_id")
)
public class InboundMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "external_id", nullable = false, length = 255)
    private String externalId;

    @Column(name = "sender_id", nullable = false, length = 80)
    private String senderId;

    @Column(name = "sender_name", length = 160)
    private String senderName;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 20)
    private MessageType messageType;

    @Column(name = "provider", nullable = false, length = 40)
    private String provider;

    @Lob
    @Column(name = "raw_payload")
    private String rawPayload;

    @Column(name = "media_id", length = 255)
    private String mediaId;

    @Column(name = "media_url", length = 1024)
    private String mediaUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private InboundStatus status;

    @Column(name = "reply_text", length = 2000)
    private String replyText;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "duplicate_of_id")
    private Long duplicateOfId;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (receivedAt == null) {
            receivedAt = now;
        }
        if (createdAt == null) {
            createdAt = now;
        }
        if (status == null) {
            status = InboundStatus.RECEIVED;
        }
        if (provider == null) {
            provider = "fixture";
        }
    }
}
