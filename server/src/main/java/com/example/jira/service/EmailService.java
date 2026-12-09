
package com.example.jira.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger logger =
            LoggerFactory.getLogger(EmailService.class);

    private static final String RESEND_API_URL =
            "https://api.resend.com/emails";

    @Value("${RESEND_API_KEY:}")
    private String resendApiKey;

    @Value("${RESEND_FROM_EMAIL:onboarding@resend.dev}")
    private String resendFromEmail;

    private final HttpClient httpClient;

    public EmailService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public boolean sendEmail(
            String to,
            String subject,
            String htmlBody
    ) {

        if (resendApiKey == null || resendApiKey.isBlank()) {
            logger.warn(
                    "Skipping email to {} because Resend API key is not configured.",
                    to
            );
            return false;
        }

        try {
            String jsonBody = "{"
                    + "\"from\":\"" + escapeJson(resendFromEmail) + "\","
                    + "\"to\":[\"" + escapeJson(to) + "\"],"
                    + "\"subject\":\"" + escapeJson(subject) + "\","
                    + "\"html\":\"" + escapeJson(htmlBody) + "\""
                    + "}";

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(RESEND_API_URL))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bearer " + resendApiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            int statusCode = response.statusCode();

            if (statusCode >= 200 && statusCode < 300) {
                logger.info(
                        "Email sent successfully to {}. Resend response: {}",
                        to,
                        response.body()
                );
                return true;
            }

            logger.error(
                    "Resend email failed for {}. HTTP status: {}, response: {}",
                    to,
                    statusCode,
                    response.body()
            );

            return false;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            logger.error(
                    "Email sending interrupted for {}.",
                    to
            );

            return false;

        } catch (IOException | IllegalArgumentException e) {
            logger.error(
                    "Failed to send email to {}. Error: {}",
                    to,
                    e.getMessage()
            );

            return false;
        }
    }

    private String escapeJson(String value) {
        if (value == null) {
            return "";
        }

        StringBuilder escaped = new StringBuilder();

        for (char c : value.toCharArray()) {
            switch (c) {
                case '"':
                    escaped.append("\\\"");
                    break;
                case '\\':
                    escaped.append("\\\\");
                    break;
                case '\b':
                    escaped.append("\\b");
                    break;
                case '\f':
                    escaped.append("\\f");
                    break;
                case '\n':
                    escaped.append("\\n");
                    break;
                case '\r':
                    escaped.append("\\r");
                    break;
                case '\t':
                    escaped.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) c));
                    } else {
                        escaped.append(c);
                    }
            }
        }

        return escaped.toString();
    }
}
