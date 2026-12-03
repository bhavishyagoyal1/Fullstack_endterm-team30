package com.munimai.inbound;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "transcripts",
        uniqueConstraints = @UniqueConstraint(name = "uk_transcripts_inbound_message", columnNames = "inbound_message_id")
)
public class Transcript {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inbound_message_id", nullable = false)
    private Long inboundMessageId;

    @Lob
    @Column(name = "text", nullable = false)
    private String text;

    @Column(name = "language", nullable = false, length = 20)
    private String language;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @Column(name = "engine", nullable = false, length = 40)
    private String engine;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
