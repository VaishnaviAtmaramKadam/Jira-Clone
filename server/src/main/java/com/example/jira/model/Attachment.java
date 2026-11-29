package com.example.jira.model;

import java.time.Instant;
import java.util.UUID;

public class Attachment {

    private String id = UUID.randomUUID().toString();
    private String originalFilename;
    private String storedFilename;
    private String fileType;
    private long fileSize;
    private String uploaderId;
    private String uploaderName;
    private Instant uploadedAt = Instant.now();

    public Attachment() {
    }

    public Attachment(String id, String originalFilename, String storedFilename, String fileType,
                      long fileSize, String uploaderId, String uploaderName, Instant uploadedAt) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.originalFilename = originalFilename;
        this.storedFilename = storedFilename;
        this.fileType = fileType;
        this.fileSize = fileSize;
        this.uploaderId = uploaderId;
        this.uploaderName = uploaderName;
        this.uploadedAt = uploadedAt != null ? uploadedAt : Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getStoredFilename() {
        return storedFilename;
    }

    public void setStoredFilename(String storedFilename) {
        this.storedFilename = storedFilename;
    }

    public String getFileType() {
        return fileType;
    }

    public void setFileType(String fileType) {
        this.fileType = fileType;
    }

    public long getFileSize() {
        return fileSize;
    }

    public void setFileSize(long fileSize) {
        this.fileSize = fileSize;
    }

    public String getUploaderId() {
        return uploaderId;
    }

    public void setUploaderId(String uploaderId) {
        this.uploaderId = uploaderId;
    }

    public String getUploaderName() {
        return uploaderName;
    }

    public void setUploaderName(String uploaderName) {
        this.uploaderName = uploaderName;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(Instant uploadedAt) {
        this.uploadedAt = uploadedAt;
    }
}
