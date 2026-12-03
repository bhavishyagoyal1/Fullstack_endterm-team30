package com.munimai.authentication.config;

import com.munimai.authentication.domain.AppUser;
import com.munimai.authentication.domain.UserRole;
import com.munimai.authentication.repository.AppUserRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "munimai.auth.bootstrap", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AuthBootstrap implements ApplicationRunner {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AuthProperties.Bootstrap bootstrap = properties.getBootstrap();
        if (userRepository.existsByUsernameIgnoreCase(bootstrap.getUsername())) {
            return;
        }

        AppUser user = new AppUser();
        user.setUsername(bootstrap.getUsername());
        user.setPasswordHash(passwordEncoder.encode(bootstrap.getPassword()));
        user.setDisplayName(bootstrap.getDisplayName());
        user.setRole(UserRole.OWNER);
        user.setEnabled(true);
        user.setCreatedAt(Instant.now());
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);

        log.info("Seeded demo user '{}'. Change the default password with MUNIMAI_AUTH_BOOTSTRAP_PASSWORD before production use.",
                bootstrap.getUsername());
    }
}
