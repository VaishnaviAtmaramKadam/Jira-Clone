package com.example.jira.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MailCredentialValidator {

    @Value("${spring.mail.username}")
    private String username;

    @Value("${spring.mail.password}")
    private String password;

    @PostConstruct
    void validateConfiguration() {
        if (username == null || username.isBlank()) {
            throw new IllegalStateException("spring.mail.username must be configured");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("spring.mail.password must be configured");
        }
    }
}
