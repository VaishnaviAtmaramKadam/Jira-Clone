package com.example.jira.controller;

import com.example.jira.service.WebSocketSubscriptionRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.MessageDeliveryException;

import java.security.Principal;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class WebSocketPresenceControllerTest {

    @Test
    void heartbeatRenewsPresenceForAuthenticatedSession() {
        WebSocketSubscriptionRegistry registry = mock(WebSocketSubscriptionRegistry.class);
        WebSocketPresenceController controller = new WebSocketPresenceController(registry);
        Principal principal = () -> "user-id";

        controller.renewPresence("project-id", "session-id", principal);

        verify(registry).renewPresence("session-id", "user-id", "project-id");
    }

    @Test
    void heartbeatRejectsMissingPrincipal() {
        WebSocketSubscriptionRegistry registry = mock(WebSocketSubscriptionRegistry.class);
        WebSocketPresenceController controller = new WebSocketPresenceController(registry);

        assertThrows(MessageDeliveryException.class,
                () -> controller.renewPresence("project-id", "session-id", null));
        verifyNoInteractions(registry);
    }
}
