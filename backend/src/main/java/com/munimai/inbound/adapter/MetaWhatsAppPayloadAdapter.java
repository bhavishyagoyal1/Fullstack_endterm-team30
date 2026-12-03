package com.munimai.inbound.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.munimai.inbound.MessageType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MetaWhatsAppPayloadAdapter implements InboundPayloadAdapter {

    @Override
    public boolean supports(JsonNode payload) {
        return payload != null && ("whatsapp_business_account".equals(payload.path("object").asText())
                || payload.has("entry"));
    }

    @Override
    public List<NormalizedInboundMessage> parse(JsonNode payload, String rawPayload) {
        List<NormalizedInboundMessage> results = new ArrayList<>();
        JsonNode entries = payload.path("entry");
        if (!entries.isArray()) {
            return results;
        }
        for (JsonNode entry : entries) {
            for (JsonNode change : entry.path("changes")) {
                JsonNode value = change.path("value");
                Map<String, String> names = new HashMap<>();
                for (JsonNode contact : value.path("contacts")) {
                    names.put(contact.path("wa_id").asText(), contact.path("profile").path("name").asText(null));
                }
                for (JsonNode message : value.path("messages")) {
                    String externalId = message.path("id").asText();
                    String sender = message.path("from").asText();
                    String type = message.path("type").asText();
                    if ("audio".equalsIgnoreCase(type)) {
                        results.add(new NormalizedInboundMessage(
                                externalId,
                                sender,
                                names.get(sender),
                                MessageType.AUDIO,
                                null,
                                message.path("audio").path("id").asText(null),
                                message.path("audio").path("link").asText(null),
                                null,
                                null,
                                rawPayload,
                                epoch(message.path("timestamp").asText()),
                                "whatsapp"
                        ));
                    } else {
                        results.add(new NormalizedInboundMessage(
                                externalId,
                                sender,
                                names.get(sender),
                                MessageType.TEXT,
                                message.path("text").path("body").asText(""),
                                null,
                                null,
                                null,
                                null,
                                rawPayload,
                                epoch(message.path("timestamp").asText()),
                                "whatsapp"
                        ));
                    }
                }
            }
        }
        return results;
    }

    private Instant epoch(String timestamp) {
        try {
            return Instant.ofEpochSecond(Long.parseLong(timestamp));
        } catch (NumberFormatException exception) {
            return Instant.now();
        }
    }

    @Override
    public String provider() {
        return "whatsapp";
    }
}
