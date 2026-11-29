package com.example.jira.config;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MailCredentialValidatorTest {

    @Test
    void rejectsBlankUsername() {
        MailCredentialValidator validator = validator(" ", "configured");

        assertThrows(IllegalStateException.class, validator::validateConfiguration);
    }

    @Test
    void rejectsBlankPassword() {
        MailCredentialValidator validator = validator("configured", "");

        assertThrows(IllegalStateException.class, validator::validateConfiguration);
    }

    @Test
    void acceptsConfiguredCredentials() {
        MailCredentialValidator validator = validator("configured", "configured");

        assertDoesNotThrow(validator::validateConfiguration);
    }

    private MailCredentialValidator validator(String username, String password) {
        MailCredentialValidator validator = new MailCredentialValidator();
        ReflectionTestUtils.setField(validator, "username", username);
        ReflectionTestUtils.setField(validator, "password", password);
        return validator;
    }
}
