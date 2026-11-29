package com.example.jira.controller;

import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HealthControllerTest {

    @Test
    void healthcheckReturnsUsefulStatusWithoutWritingConfigurationToConsole() throws Exception {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoDatabase database = mock(MongoDatabase.class);
        when(mongoTemplate.getDb()).thenReturn(database);
        Healthcontoller controller = new Healthcontoller(mongoTemplate);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ByteArrayOutputStream error = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        String response;
        try (PrintStream capturedOut = new PrintStream(output, true, StandardCharsets.UTF_8);
             PrintStream capturedErr = new PrintStream(error, true, StandardCharsets.UTF_8)) {
            System.setOut(capturedOut);
            System.setErr(capturedErr);
            response = controller.healthcheck();
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }

        assertEquals("MongoDB connected Successfully", response);
        assertEquals("", output.toString(StandardCharsets.UTF_8));
        assertEquals("", error.toString(StandardCharsets.UTF_8));
        verify(database).runCommand(new Document("ping", 1));
    }

    @Test
    void healthcheckFailureDoesNotExposeMongoConfigurationOrExceptionDetails() throws Exception {
        String sensitiveUri =
                "mongodb+srv://health-user:health-password@private-host.example/private-db?authSource=admin";
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        MongoDatabase database = mock(MongoDatabase.class);
        when(mongoTemplate.getDb()).thenReturn(database);
        when(database.runCommand(new Document("ping", 1)))
                .thenThrow(new IllegalStateException("Connection failed for " + sensitiveUri));
        Healthcontoller controller = new Healthcontoller(mongoTemplate);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ByteArrayOutputStream error = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        String response;
        try (PrintStream capturedOut = new PrintStream(output, true, StandardCharsets.UTF_8);
             PrintStream capturedErr = new PrintStream(error, true, StandardCharsets.UTF_8)) {
            System.setOut(capturedOut);
            System.setErr(capturedErr);
            response = controller.healthcheck();
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }

        String consoleOutput = output.toString(StandardCharsets.UTF_8)
                + error.toString(StandardCharsets.UTF_8);
        assertEquals("MongoDB connection unavailable", response);
        assertFalse(response.contains(sensitiveUri));
        assertFalse(response.contains("health-user"));
        assertFalse(response.contains("health-password"));
        assertFalse(response.contains("private-host.example"));
        assertFalse(response.contains("private-db"));
        assertEquals("", consoleOutput);
    }
}
