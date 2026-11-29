package com.example.jira.controller;

import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.net.URI;

@CrossOrigin(origins = "*")
@RestController
public class Healthcontoller {

    private final MongoTemplate mongoTemplate;

    public Healthcontoller(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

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
