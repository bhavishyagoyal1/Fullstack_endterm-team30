package com.munimai.media;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "munimai.ai.whisper")
public class WhisperProperties {

    /**
     * fixture or http.
     */
    private String provider = "fixture";

    private String baseUrl = "https://api.openai.com/v1";

    private String apiKey = "";

    private String model = "whisper-1";

    private int timeoutSeconds = 60;
}
