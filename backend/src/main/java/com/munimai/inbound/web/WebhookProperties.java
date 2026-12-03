package com.munimai.inbound.web;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "munimai.webhook")
public class WebhookProperties {

    private String verifyToken = "munimai-dev-verify";

    private String appSecret = "";

    private List<String> allowedSenders = new ArrayList<>(List.of(
            "+919876543210",
            "+919812345678",
            "+919900000001"
    ));
}
