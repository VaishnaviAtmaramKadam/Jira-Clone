package com.example.jira.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "projects")
public class Project {

    @Id
    private ObjectId id;

    private String name;
    private String key;
    private String ownerId;
    private String projectManagerId;
    @org.springframework.data.annotation.Transient
    private String projectManagerName;
    private List<String> memberIds = new ArrayList<>();
    private String description;
    private Instant createdAt = Instant.now();

    public String getId() {
        return id != null ? id.toHexString() : null;
    }

    public ObjectId getObjectId() {
        return id;
    }

    public void setId(ObjectId id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getProjectManagerId() { return projectManagerId; }

    public void setProjectManagerId(String projectManagerId) { this.projectManagerId = projectManagerId; }

    public String getProjectManagerName() { return projectManagerName; }

    public void setProjectManagerName(String projectManagerName) { this.projectManagerName = projectManagerName; }

    public List<String> getMemberIds() {
        return memberIds;
    }

    public void setMemberIds(List<String> memberIds) {
        this.memberIds = memberIds != null
                ? memberIds
                : new ArrayList<>();
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
