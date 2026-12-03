package com.munimai.inbound.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.munimai.common.BadRequestException;
import com.munimai.inbound.MessageType;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class FixturePayloadAdapter implements InboundPayloadAdapter {

    @Override
    public boolean supports(JsonNode payload) {
        return payload != null && (payload.has("messageId") || payload.has("messages"));
    }

    @Override
    public List<NormalizedInboundMessage> parse(JsonNode payload, String rawPayload) {
        List<NormalizedInboundMessage> messages = new ArrayList<>();
        if (payload.has("messages") && payload.get("messages").isArray()) {
            for (JsonNode node : payload.get("messages")) {
                messages.add(parseOne(node, rawPayload));
            }
        } else {
            messages.add(parseOne(payload, rawPayload));
        }
        return messages;
    }

    private NormalizedInboundMessage parseOne(JsonNode node, String rawPayload) {
        String externalId = text(node, "messageId");
        if (externalId == null || externalId.isBlank()) {
            throw new BadRequestException("Fixture message is missing messageId");
        }
        String sender = text(node, "from");
        if (sender == null || sender.isBlank()) {
            throw new BadRequestException("Fixture message is missing from (sender)");
        }
        String typeValue = text(node, "type");
        MessageType type = typeValue != null && typeValue.equalsIgnoreCase("audio")
                ? MessageType.AUDIO : MessageType.TEXT;
        String text = text(node, "text");
        JsonNode textNode = node.get("text");
        if (text == null && textNode != null && textNode.isObject()) {
            text = text(textNode, "body");
        }
        String mediaId = null;
        String mediaUrl = null;
        JsonNode audioNode = node.get("audio");
        if (audioNode != null && audioNode.isObject()) {
            mediaId = text(audioNode, "id");
            mediaUrl = text(audioNode, "link");
        }
        if (mediaId == null) {
            mediaId = text(node, "mediaId");
        }
        if (mediaUrl == null) {
            mediaUrl = text(node, "mediaUrl");
        }
        String transcript = text(node, "transcript");
        if (transcript == null && audioNode != null) {
            transcript = text(audioNode, "transcript");
        }

        return new NormalizedInboundMessage(
                externalId,
                sender,
                text(node, "senderName"),
                type,
                text,
                mediaId,
                mediaUrl,
                transcript,
                text(node, "language"),
                rawPayload,
                parseInstant(node.get("timestamp")),
                "fixture"
        );
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private Instant parseInstant(JsonNode node) {
        if (node == null || node.isNull()) {
            return Instant.now();
        }
        if (node.isNumber()) {
            long value = node.asLong();
            return value > 10_000_000_000L ? Instant.ofEpochMilli(value) : Instant.ofEpochSecond(value);
        }
        try {
            return Instant.parse(node.asText());
        } catch (DateTimeParseException exception) {
            return Instant.now();
        }
    }

    @Override
    public String provider() {
        return "fixture";
    }
}
