package com.example.jira.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${app.email.apps-script-url:}")
    private String appsScriptUrl;

    @Value("${app.email.apps-script-secret:}")
    private String appsScriptSecret;

    public EmailService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public boolean sendEmail(String to, String subject, String htmlBody) {
        if (appsScriptUrl == null || appsScriptUrl.isBlank()
                || appsScriptSecret == null || appsScriptSecret.isBlank()) {
            logger.error("Cannot send email: Google Apps Script URL or secret is not configured.");
            return false;
        }

        try {
            var payload = objectMapper.createObjectNode();
            payload.put("secret", appsScriptSecret);
            payload.put("to", to);
            payload.put("subject", subject);
            payload.put("htmlBody", htmlBody);
            payload.put("textBody", "Please open this email in an HTML-compatible email client.");

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(appsScriptUrl))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                logger.error("Google Apps Script email request failed with HTTP status {}.", response.statusCode());
                return false;
            }

            JsonNode result = objectMapper.readTree(response.body());
            boolean sent = result.path("success").asBoolean(false);
            if (sent) {
                logger.info("Email request accepted by Google Apps Script for {}.", to);
                return true;
            }

            logger.error("Google Apps Script rejected email request: {}",
                    result.path("message").asText("Unknown error"));
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Google Apps Script email request was interrupted.", e);
            return false;
        } catch (Exception e) {
            logger.error("Google Apps Script email request failed: {}", e.getMessage());
            return false;
        }
    }
}
