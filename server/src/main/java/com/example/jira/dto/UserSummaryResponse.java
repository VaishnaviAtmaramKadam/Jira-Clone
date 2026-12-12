package com.example.jira.dto;

import com.example.jira.model.User;

public record UserSummaryResponse(String id, String name, String email, String avatar, boolean emailNotificationsEnabled) {

    public static UserSummaryResponse from(User user) {
        return new UserSummaryResponse(user.getId(), user.getName(), user.getEmail(), user.getAvatar(), user.isEmailNotificationsEnabled());
    }
}
