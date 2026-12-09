package com.example.jira.dto;

public class UpdateProfileRequest {

    private String name;
    private String email;
    private String avatar;
    private String group;
    private Boolean emailNotificationsEnabled;

    public UpdateProfileRequest() {
    }

    public UpdateProfileRequest(String name, String email, String avatar, String group) {
        this.name = name;
        this.email = email;
        this.avatar = avatar;
        this.group = group;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public Boolean getEmailNotificationsEnabled() {
        return emailNotificationsEnabled;
    }

    public void setEmailNotificationsEnabled(Boolean enabled) {
        this.emailNotificationsEnabled = enabled;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }
}
