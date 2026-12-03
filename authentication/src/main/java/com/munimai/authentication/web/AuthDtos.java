package com.munimai.authentication.web;

import jakarta.validation.constraints.NotBlank;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {
    }

    public record LoginResponse(
            String token,
            String tokenType,
            java.time.Instant expiresAt,
            UserView user
    ) {
    }

    public record UserView(
            Long id,
            String username,
            String displayName,
            String role
    ) {
    }
}
