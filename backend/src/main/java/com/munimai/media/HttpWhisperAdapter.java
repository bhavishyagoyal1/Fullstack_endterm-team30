package com.munimai.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munimai.common.BadRequestException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Optional real Whisper adapter. It downloads the media URL supplied by the webhook
 * and posts the bytes to an OpenAI-compatible /audio/transcriptions endpoint.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "munimai.ai.whisper", name = "provider", havingValue = "http")
public class HttpWhisperAdapter implements WhisperAdapter {

    private final WhisperProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public TranscriptionResult transcribe(AudioInput input) {
        if (input.mediaUrl() == null || input.mediaUrl().isBlank()) {
            throw new BadRequestException("Audio media URL is required for the HTTP Whisper adapter");
        }
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            throw new BadRequestException("MUNIMAI_AI_WHISPER_API_KEY is required for the HTTP Whisper adapter");
        }

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(properties.getTimeoutSeconds()));
        RestClient client = RestClient.builder().requestFactory(requestFactory).build();

        byte[] audio = client.get().uri(input.mediaUrl()).retrieve().body(byte[].class);
        if (audio == null || audio.length == 0) {
            throw new BadRequestException("Could not download audio from the supplied media URL");
        }

        String fileName = input.mediaId() == null || input.mediaId().isBlank()
                ? "voice-note.ogg" : input.mediaId() + ".ogg";
        ByteArrayResource resource = new ByteArrayResource(audio) {
            @Override
            public String getFilename() {
                return fileName;
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", resource);
        body.add("model", properties.getModel());
        body.add("response_format", "json");
        if (input.language() != null && !input.language().isBlank() && !"auto".equalsIgnoreCase(input.language())) {
            body.add("language", input.language());
        }

        byte[] response = client.post()
                .uri(properties.getBaseUrl() + "/audio/transcriptions")
                .headers(headers -> headers.setBearerAuth(properties.getApiKey()))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(byte[].class);

        try {
            JsonNode json = objectMapper.readTree(response == null ? new byte[0] : response);
            String text = json.path("text").asText("");
            if (text.isBlank()) {
                throw new BadRequestException("Whisper returned an empty transcript");
            }
            return new TranscriptionResult(text, input.language() == null ? "auto" : input.language(), 0.9, "whisper-http");
        } catch (BadRequestException exception) {
            throw exception;
        } catch (Exception exception) {
            log.error("Unable to parse Whisper response", exception);
            throw new BadRequestException("Unable to parse Whisper response");
        }
    }

    @Override
    public String provider() {
        return "http";
    }
}
