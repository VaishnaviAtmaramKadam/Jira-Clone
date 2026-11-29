package com.example.jira.dto;

public class AddMemberRequest {

    private String email;
    private String name;
    private String group;
    private String role;

    public AddMemberRequest() {
    }

    public AddMemberRequest(String email, String name, String group, String role) {
        this.email = email;
        this.name = name;
        this.group = group;
        this.role = role;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
