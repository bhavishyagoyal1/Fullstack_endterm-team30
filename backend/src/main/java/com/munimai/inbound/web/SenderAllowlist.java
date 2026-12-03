package com.munimai.inbound.web;

import com.munimai.common.TextNormalizer;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SenderAllowlist {

    private final WebhookProperties properties;

    public boolean isAllowed(String senderId) {
        String sender = TextNormalizer.normalizePhone(senderId);
        if (sender.isBlank()) {
            return false;
        }
        List<String> allowed = properties.getAllowedSenders();
        for (String entry : allowed) {
            if (sender.equals(TextNormalizer.normalizePhone(entry))) {
                return true;
            }
        }
        return false;
    }
}
