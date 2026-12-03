package com.munimai.inbound.adapter;

import com.munimai.inbound.MessageType;
import java.time.Instant;

public record NormalizedInboundMessage(
        String externalId,
        String senderId,
        String senderName,
        MessageType type,
        String text,
        String mediaId,
        String mediaUrl,
        String fixtureTranscript,
        String language,
        String rawPayload,
        Instant receivedAt,
        String provider
) {
}
