package com.example.jira.config;

import org.springframework.stereotype.Component;

/**
 * Retained for backwards compatibility.
 * Email delivery now uses the Google Apps Script endpoint and does not
 * require SMTP username/password credentials.
 */
@Component
public class MailCredentialValidator {
}
