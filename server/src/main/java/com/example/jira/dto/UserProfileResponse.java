package com.example.jira.dto;

import java.time.Instant;

import com.example.jira.model.User;

public record UserProfileResponse(
        String id,
        String name,
        String email,
        String role,
        String group,
        String avatar,
        Instant createdAt,
        String pendingEmail,
        boolean emailNotificationsEnabled) {

    public UserProfileResponse(String id, String name, String email, String role, String group, String avatar, Instant createdAt) {
        this(id, name, email, role, group, avatar, createdAt, null, true);
    }

    public UserProfileResponse(String id, String name, String email, String role, String group, String avatar, Instant createdAt, String pendingEmail) {
        this(id, name, email, role, group, avatar, createdAt, pendingEmail, true);
    }

    public static UserProfileResponse from(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getGroup(),
                user.getAvatar(),
                user.getCreatedAt(),
                user.getPendingEmail(),
                user.isEmailNotificationsEnabled());
    }
}
