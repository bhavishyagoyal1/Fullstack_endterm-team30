package com.munimai.inbound.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public interface InboundPayloadAdapter {

    boolean supports(JsonNode payload);

    List<NormalizedInboundMessage> parse(JsonNode payload, String rawPayload);

    String provider();
}
