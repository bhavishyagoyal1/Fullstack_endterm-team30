package com.munimai.authentication.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munimai.authentication.config.AuthProperties;
import com.munimai.authentication.domain.AppUser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final AuthProperties properties;

    public JwtService(ObjectMapper objectMapper, AuthProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public String issue(AppUser user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getTtlMinutes() * 60);

        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", properties.getIssuer());
        claims.put("sub", user.getUsername());
        claims.put("uid", user.getId());
        claims.put("name", user.getDisplayName());
        claims.put("role", user.getRole().name());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", expiresAt.getEpochSecond());

        try {
            String encodedHeader = encode(objectMapper.writeValueAsBytes(header));
            String encodedClaims = encode(objectMapper.writeValueAsBytes(claims));
            String signingInput = encodedHeader + "." + encodedClaims;
            return signingInput + "." + encode(sign(signingInput));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to create JWT", exception);
        }
    }

    public JwtClaims verify(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw new IllegalArgumentException("Malformed token");
            }
            String signingInput = parts[0] + "." + parts[1];
            byte[] expected = sign(signingInput);
            byte[] actual = URL_DECODER.decode(parts[2]);
            if (!MessageDigest.isEqual(expected, actual)) {
                throw new IllegalArgumentException("Invalid token signature");
            }
            JsonNode payload = objectMapper.readTree(URL_DECODER.decode(parts[1]));
            if (!properties.getIssuer().equals(payload.path("iss").asText())) {
                throw new IllegalArgumentException("Invalid token issuer");
            }
            Instant expiresAt = Instant.ofEpochSecond(payload.path("exp").asLong());
            if (expiresAt.isBefore(Instant.now())) {
                throw new IllegalArgumentException("Token expired");
            }
            return new JwtClaims(
                    payload.path("sub").asText(),
                    payload.path("name").asText(),
                    payload.path("role").asText(),
                    payload.path("uid").asLong(),
                    expiresAt
            );
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid token", exception);
        }
    }

    public Instant expiryForNewToken() {
        return Instant.now().plusSeconds(properties.getTtlMinutes() * 60);
    }

    private byte[] sign(String value) throws NoSuchAlgorithmException, java.security.InvalidKeyException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
    }

    private String encode(byte[] value) {
        return URL_ENCODER.encodeToString(value);
    }

    public record JwtClaims(String subject, String displayName, String role, long userId, Instant expiresAt) {
    }
}
