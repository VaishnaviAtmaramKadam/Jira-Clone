package com.example.jira.dto;

import java.util.ArrayList;
import java.util.List;

import com.example.jira.model.User;

public class ProjectResponse {

    private String id;
    private String name;
    private String description;
    private User owner;
    private List<String> memberIds;
    private List<User> members;

    public ProjectResponse(
            String id,
            String name,
            String description,
            User owner,
            List<String> memberIds,
            List<User> members) {

        this.id = id;
        this.name = name;
        this.description = description;
        this.owner = owner;

        this.memberIds = memberIds != null
                ? memberIds
                : new ArrayList<>();

        this.members = members != null
                ? members
                : new ArrayList<>();
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public User getOwner() {
        return owner;
    }

    public List<String> getMemberIds() {
        return memberIds;
    }

    public List<User> getMembers() {
        return members;
    }
}
