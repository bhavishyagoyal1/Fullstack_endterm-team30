package com.munimai.authentication.web;

import com.munimai.authentication.domain.AppUser;
import com.munimai.authentication.repository.AppUserRepository;
import com.munimai.authentication.service.JwtService;
import com.munimai.common.ApiException;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @PostMapping("/login")
    public AuthDtos.LoginResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        AppUser user = userRepository.findByUsernameIgnoreCase(request.username().trim())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password"));

        if (!user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }

        String token = jwtService.issue(user);
        return new AuthDtos.LoginResponse(
                token,
                "Bearer",
                jwtService.expiryForNewToken(),
                new AuthDtos.UserView(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole().name())
        );
    }

    @GetMapping("/me")
    public AuthDtos.UserView me(Principal principal) {
        AppUser user = userRepository.findByUsernameIgnoreCase(principal.getName())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "User no longer exists"));
        return new AuthDtos.UserView(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole().name());
    }
}
