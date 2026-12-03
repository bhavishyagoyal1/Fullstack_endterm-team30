package com.munimai.inbound.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.munimai.common.BadRequestException;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class WebhookMessageParser {

    private final List<InboundPayloadAdapter> adapters;

    public WebhookMessageParser(List<InboundPayloadAdapter> adapters) {
        this.adapters = adapters;
    }

    public List<NormalizedInboundMessage> parse(JsonNode payload, String rawPayload) {
        for (InboundPayloadAdapter adapter : adapters) {
            if (adapter.supports(payload)) {
                return adapter.parse(payload, rawPayload);
            }
        }
        throw new BadRequestException(
                "UNSUPPORTED_WEBHOOK_PAYLOAD",
                "Payload is neither a Meta WhatsApp webhook nor a fixture message"
        );
    }
}
