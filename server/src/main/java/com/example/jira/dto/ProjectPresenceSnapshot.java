package com.example.jira.dto;

import java.util.List;

public record ProjectPresenceSnapshot(
        String eventType,
        String projectId,
        List<CollaboratorPresence> collaborators) { }
