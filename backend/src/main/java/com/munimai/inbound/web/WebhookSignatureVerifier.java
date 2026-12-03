package com.munimai.inbound.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WebhookSignatureVerifier {

    private final WebhookProperties properties;

    public boolean isValid(String rawPayload, String signatureHeader) {
        if (properties.getAppSecret() == null || properties.getAppSecret().isBlank()) {
            return true;
        }
        if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getAppSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
            byte[] actual = hexToBytes(signatureHeader.substring("sha256=".length()));
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception exception) {
            return false;
        }
    }

    private byte[] hexToBytes(String hex) {
        int length = hex.length();
        byte[] bytes = new byte[length / 2];
        for (int index = 0; index < length; index += 2) {
            bytes[index / 2] = (byte) ((Character.digit(hex.charAt(index), 16) << 4)
                    + Character.digit(hex.charAt(index + 1), 16));
        }
        return bytes;
    }
}
