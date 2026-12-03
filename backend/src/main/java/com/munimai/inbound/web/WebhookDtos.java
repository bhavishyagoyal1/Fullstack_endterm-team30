package com.munimai.inbound.web;

import java.util.List;

public final class WebhookDtos {

    private WebhookDtos() {
    }

    public record WebhookResponse(List<WebhookResult> results) {
    }

    public record WebhookResult(
            String messageId,
            String status,
            boolean duplicate,
            Long inboundMessageId,
            String originalStatus,
            String confirmationToken,
            Long ledgerEntryId,
            String reply
    ) {
    }

    public record WebhookError(String messageId, String status, String reply) {
    }
}
