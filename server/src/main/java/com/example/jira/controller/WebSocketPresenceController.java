package com.example.jira.controller;

import com.example.jira.service.WebSocketSubscriptionRegistry;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class WebSocketPresenceController {

    private final WebSocketSubscriptionRegistry subscriptionRegistry;

    public WebSocketPresenceController(WebSocketSubscriptionRegistry subscriptionRegistry) {
        this.subscriptionRegistry = subscriptionRegistry;
    }

    @MessageMapping("/project/{projectId}/presence/heartbeat")
    public void renewPresence(
            @DestinationVariable String projectId,
            @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId,
            Principal principal) {
        if (principal == null) {
            throw new MessageDeliveryException("Unauthorized presence heartbeat");
        }
        subscriptionRegistry.renewPresence(sessionId, principal.getName(), projectId);
    }
}
