package com.munimai.authentication.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "munimai.auth")
public class AuthProperties {

    /**
     * HMAC secret used to sign JWTs. Override with MUNIMAI_AUTH_SECRET outside local development.
     */
    private String secret = "munimai-development-hmac-secret-change-me-2026";

    private String issuer = "munimai";

    private long ttlMinutes = 480;

    private final Bootstrap bootstrap = new Bootstrap();

    @Getter
    @Setter
    public static class Bootstrap {
        private boolean enabled = true;
        private String username = "owner";
        private String password = "munimai123";
        private String displayName = "Shop Owner";
    }
}
