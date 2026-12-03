package com.munimai.inbound.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munimai.common.ApiException;
import com.munimai.common.BadRequestException;
import com.munimai.inbound.InboundMessageProcessingService;
import com.munimai.inbound.adapter.NormalizedInboundMessage;
import com.munimai.inbound.adapter.WebhookMessageParser;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/webhooks/whatsapp")
@RequiredArgsConstructor
public class WhatsAppWebhookController {

    private final ObjectMapper objectMapper;
    private final WebhookProperties webhookProperties;
    private final WebhookSignatureVerifier signatureVerifier;
    private final WebhookMessageParser messageParser;
    private final SenderAllowlist senderAllowlist;
    private final InboundMessageProcessingService processingService;

    @GetMapping
    public ResponseEntity<String> verify(
            @RequestParam(name = "hub.mode", required = false) String mode,
            @RequestParam(name = "hub.verify_token", required = false) String token,
            @RequestParam(name = "hub.challenge", required = false) String challenge
    ) {
        if ("subscribe".equals(mode) && webhookProperties.getVerifyToken().equals(token)) {
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_PLAIN)
                    .body(challenge == null ? "" : challenge);
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Webhook verification failed");
    }

    @PostMapping
    public ResponseEntity<WebhookDtos.WebhookResponse> receive(
            @RequestBody(required = false) String rawBody,
            @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature
    ) {
        if (rawBody == null || rawBody.isBlank()) {
            throw new BadRequestException("Webhook body is empty");
        }
        if (!signatureVerifier.isValid(rawBody, signature)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK_SIGNATURE",
                    "X-Hub-Signature-256 verification failed");
        }

        JsonNode payload;
        try {
            payload = objectMapper.readTree(rawBody);
        } catch (Exception exception) {
            throw new BadRequestException("Webhook body is not valid JSON");
        }

        List<NormalizedInboundMessage> messages = messageParser.parse(payload, rawBody);
        if (messages.isEmpty()) {
            throw new BadRequestException("Webhook contained no inbound messages");
        }

        List<WebhookDtos.WebhookResult> results = new ArrayList<>();
        int denied = 0;
        for (NormalizedInboundMessage message : messages) {
            if (!senderAllowlist.isAllowed(message.senderId())) {
                denied++;
                results.add(new WebhookDtos.WebhookResult(
                        message.externalId(), "DENIED", false, null, null, null, null,
                        "Sender is not on the allowlist"
                ));
                log.warn("Rejected webhook message {} from non-allowlisted sender {}", message.externalId(),
                        message.senderId());
                continue;
            }
            results.add(processingService.handle(message));
        }

        if (denied == messages.size()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new WebhookDtos.WebhookResponse(results));
        }
        return ResponseEntity.ok(new WebhookDtos.WebhookResponse(results));
    }
}
