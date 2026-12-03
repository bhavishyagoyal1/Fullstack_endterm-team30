package com.munimai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

// Authentication is JWT-only; excluding the auto-config prevents Spring Boot from
// generating a throwaway in-memory user and password on every start.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class MunimAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MunimAiApplication.class, args);
    }
}
