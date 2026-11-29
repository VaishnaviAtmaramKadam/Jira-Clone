package com.example.jira.controller;

import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.net.URI;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;

@CrossOrigin(origins = "*")
@RestController
public class Healthcontoller {

    private final MongoTemplate mongoTemplate;

    public Healthcontoller(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    // ----- Diagnostic logger -------------------------------------------------
    private static final Logger LOG = LoggerFactory.getLogger(Healthcontoller.class);

    @Value("${spring.data.mongodb.uri:}")
    private String mongoUri;

    @PostConstruct
    void logMongoUri() {
        if (mongoUri == null || mongoUri.isBlank()) {
            LOG.warn("MongoDB URI is not set – Spring will fall back to the default (localhost:27017).");
            return;
        }
        String sanitized = mongoUri.replaceAll("(mongodb(?:\\+srv)?://[^:@]+:)[^@]+(@.*)", "$1****$2");
        LOG.info("Effective MongoDB URI (password masked): {}", sanitized);
    }
    // -----------------------------------------------------------------------

    @GetMapping("/health")
    public String healthcheck() {
        try {
            mongoTemplate.getDb().runCommand(new Document("ping", 1));
            String uri = System.getenv("SPRING_DATA_MONGODB_URI");
            if (uri != null && !uri.isEmpty()) {
                try {
                    String host = new java.net.URI(uri).getHost();
                    return "MongoDB connected Successfully; URI host: " + host;
                } catch (Exception e) {
                    return "MongoDB connected Successfully; URI host: unknown";
                }
            }
            return "MongoDB connected Successfully";
        } catch (RuntimeException exception) {
            String uri = System.getenv("SPRING_DATA_MONGODB_URI");
            String hostInfo = "";
            if (uri != null && !uri.isEmpty()) {
                try {
                    hostInfo = "; URI host: " + new java.net.URI(uri).getHost();
                } catch (Exception e) {
                    hostInfo = "; URI host: unknown";
                }
            }
            return "MongoDB connection failed" + hostInfo + "; exception: " + exception.getClass().getSimpleName();
        }
    }
}
