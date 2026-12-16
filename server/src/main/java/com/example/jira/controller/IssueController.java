package com.example.jira.controller;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.dto.EstimateRequest;
import com.example.jira.dto.TimeLogRequest;
import com.example.jira.model.Attachment;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.TimeLog;
import com.example.jira.model.TimeLogAudit;
import com.example.jira.model.User;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.IssueService;

@CrossOrigin(origins = "*")
@RestController
@RequestMapping("/api/issues")
public class IssueController {

    private final IssueService issueService;
    private final com.example.jira.service.JwtService jwtService;
    private final Projectrepository projectRepository;
    private final UserRepository userRepository;
    private final com.example.jira.service.IssueChangeAuditService issueChangeAuditService;

    public IssueController(IssueService issueService) {
        this(issueService, null, null, null, null);
    }

    public IssueController(IssueService issueService, com.example.jira.service.JwtService jwtService) {
        this(issueService, jwtService, null, null, null);
    }

    public IssueController(
            IssueService issueService,
            com.example.jira.service.JwtService jwtService,
            Projectrepository projectRepository,
            UserRepository userRepository) {
        this(issueService, jwtService, projectRepository, userRepository, null);
    }

    @Autowired
    public IssueController(
            IssueService issueService,
            com.example.jira.service.JwtService jwtService,
            Projectrepository projectRepository,
            UserRepository userRepository,
            com.example.jira.service.IssueChangeAuditService issueChangeAuditService) {
        this.issueService = issueService;
        this.jwtService = jwtService;
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.issueChangeAuditService = issueChangeAuditService;
    }

    private String requireActorId(String authHeader) {
        if (authHeader == null || !authHeader.regionMatches(true, 0, "Bearer ", 0, 7)
                || jwtService == null || userRepository == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }
        String token = authHeader.substring(7).trim();
        if (!jwtService.validateToken(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }
        String actorId = jwtService.extractUserId(token);
        if (actorId == null || !ObjectId.isValid(actorId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }
        User actor = userRepository.findById(new ObjectId(actorId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Active user required"));
        if (!actor.isActive()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Active user required");
        }
        return actorId;
    }

    private void authorizeProjectMutation(String actorId, String projectId) {
        if (projectRepository == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Project authorization is unavailable");
        }
        if (!ObjectId.isValid(projectId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid project ID");
        }
        Project project = projectRepository.findById(new ObjectId(projectId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null)
                : null;
        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());
        String actorEmail = actor != null && actor.getEmail() != null ? actor.getEmail().trim() : "";
        boolean isOwner = project.getOwnerId() != null
                && (project.getOwnerId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty() && project.getOwnerId().equalsIgnoreCase(actorEmail)));
        boolean isMember = project.getMemberIds() != null && project.getMemberIds().stream()
                .anyMatch(memberId -> memberId != null
                        && (memberId.equalsIgnoreCase(actorId)
                        || (!actorEmail.isEmpty() && memberId.equalsIgnoreCase(actorEmail))));
        if (!isAdmin && !isOwner && !isMember) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Project membership is required");
        }
    }

    private Issue authorizeIssueMutation(String actorId, String issueId) {
        Issue issue = issueService.getIssueById(issueId);
        authorizeProjectMutation(actorId, issue.getProjectId());
        return issue;
    }

    private Issue snapshotIssue(Issue source) {
        Issue snapshot = new Issue();
        snapshot.setTitle(source.getTitle());
        snapshot.setDescription(source.getDescription());
        snapshot.setType(source.getType());
        snapshot.setStatus(source.getStatus());
        snapshot.setPriority(source.getPriority());
        snapshot.setAssigneeId(source.getAssigneeId());
        snapshot.setReporterId(source.getReporterId());
        snapshot.setDueDate(source.getDueDate());
        snapshot.setSprintId(source.getSprintId());
        snapshot.setDependencyIssueIds(source.getDependencyIssueIds());
        snapshot.setOriginalEstimateMinutes(source.getOriginalEstimateMinutes());
        snapshot.setRemainingEstimateMinutes(source.getRemainingEstimateMinutes());
        snapshot.setOrder(source.getOrder());
        return snapshot;
    }

    // =========================
    // EXCEPTION HANDLER
    // =========================
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage(), "error", ex.getMessage()));
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, String>> handleSecurityException(SecurityException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", ex.getMessage(), "error", ex.getMessage()));
    }

    // =========================
    // CREATE ISSUE
    // =========================
    @PostMapping
    public Issue createIssue(
            @RequestBody Issue issue,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        authorizeProjectMutation(actorId, issue.getProjectId());
        return issueService.createIssue(issue, actorId);
    }

    // =========================
    // GET ISSUES BY PROJECT
    // =========================
    private Issue filterAttachmentVisibility(Issue issue, String actorId) {
        if (issue == null) {
            return null;
        }
        try {
            issue.setAttachments(issueService.getAttachments(issue.getId(), actorId));
        } catch (SecurityException ex) {
            issue.setAttachments(Collections.emptyList());
        }
        return issue;
    }

    /*
     * Project issue lists already contain the issue and project IDs. Resolve the
     * project and actor once, then apply the same attachment visibility rules in
     * memory instead of reloading the issue, project and actor for every card.
     */
    private List<Issue> filterProjectIssueAttachments(
            List<Issue> issues, String projectId, String actorId) {
        if (issues == null || issues.isEmpty()) {
            return issues == null ? Collections.emptyList() : issues;
        }
        if (projectRepository == null || userRepository == null || !ObjectId.isValid(projectId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attachment authorization is unavailable");
        }

        Project project = projectRepository.findById(new ObjectId(projectId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        User actor = userRepository.findById(new ObjectId(actorId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Active user required"));

        String actorEmail = actor.getEmail() != null ? actor.getEmail().trim() : "";
        boolean isAdmin = "ADMIN".equalsIgnoreCase(actor.getRole());
        boolean isOwner = matchesActor(project.getOwnerId(), actorId, actorEmail);
        boolean isProjectManager = matchesActor(project.getProjectManagerId(), actorId, actorEmail);
        boolean isMember = project.getMemberIds() != null && project.getMemberIds().stream()
                .anyMatch(memberId -> matchesActor(memberId, actorId, actorEmail));
        boolean canSeeAllAttachments = isAdmin || isOwner || isProjectManager || isMember;

        for (Issue issue : issues) {
            if (issue == null) continue;
            List<Attachment> attachments = issue.getAttachments();
            if (attachments == null) {
                issue.setAttachments(Collections.emptyList());
                continue;
            }

            if (canSeeAllAttachments) continue;

            boolean isAssignee = matchesActor(issue.getAssigneeId(), actorId, actorEmail);
            if (!isAssignee) {
                issue.setAttachments(Collections.emptyList());
                continue;
            }

            issue.setAttachments(attachments.stream()
                    .filter(attachment -> attachment != null
                            && matchesActor(attachment.getUploaderId(), actorId, actorEmail))
                    .toList());
        }
        return issues;
    }

    private boolean matchesActor(String value, String actorId, String actorEmail) {
        return value != null && (value.equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty() && value.equalsIgnoreCase(actorEmail)));
    }

    @GetMapping("/project/{projectId}")
    public List<Issue> getIssuesByProject(
            @PathVariable String projectId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        List<Issue> issues = issueService.getIssuesByProject(projectId);
        return filterProjectIssueAttachments(issues, projectId, actorId);
    }

    // =========================
    // GET ISSUE BY ID
    // =========================
    @GetMapping("/{id}")    public Issue getIssueById(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return filterAttachmentVisibility(issueService.getIssueById(id), actorId);
    }

    // =========================
    // UPDATE ISSUE
    // =========================
    @PutMapping("/{id}")
    public Issue updateIssue(
            @PathVariable String id,
            @RequestBody Issue updated,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        Issue before = snapshotIssue(authorizeIssueMutation(actorId, id));
        Issue after = issueService.updateIssue(id, updated, actorId);
        if (issueChangeAuditService != null) issueChangeAuditService.recordChanges(before, after, actorId);
        return after;
    }

    // =========================
    // DELETE ISSUE
    // =========================
    @DeleteMapping("/{id}")
    public void deleteIssue(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        authorizeIssueMutation(actorId, id);
        issueService.deleteIssue(id);
    }

    // =========================
    // SUBTASKS
    // =========================
    @GetMapping("/{id}/subtasks")
    public List<Issue> getSubtasks(@PathVariable String id) {
        return issueService.getSubtasks(id);
    }

    @PostMapping("/{id}/subtasks")
    public Issue createSubtask(
            @PathVariable String id,
            @RequestBody Issue subtask,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        authorizeIssueMutation(actorId, id);
        return issueService.createSubtask(id, subtask, actorId);
    }

    // =========================
    // DEPENDENCIES
    // =========================
    @GetMapping("/{id}/dependencies")
    public List<Issue> getDependencies(@PathVariable String id) {
        return issueService.getDependencies(id);
    }

    @PutMapping("/{id}/dependencies")
    public Issue updateDependencies(
            @PathVariable String id,
            @RequestBody(required = false) List<String> dependencyIds,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        Issue before = authorizeIssueMutation(actorId, id);
        Issue after = issueService.updateDependencies(id, dependencyIds != null ? dependencyIds : Collections.emptyList());
        if (issueChangeAuditService != null) issueChangeAuditService.recordChanges(before, after, actorId);
        return after;
    }

    @GetMapping("/{id}/dependents")
    public List<Issue> getDependentIssues(@PathVariable String id) {
        return issueService.getDependentIssues(id);
    }

    @GetMapping("/{id}/blocked")
    public List<Issue> getBlockedTasks(@PathVariable String id) {
        return issueService.getBlockedTasks(id);
    }

    // =========================
    // TIME TRACKING & WORKLOGS
    // =========================
    @PostMapping("/{id}/timelogs")
    public Issue addTimeLog(
            @PathVariable String id,
            @RequestBody TimeLogRequest request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return issueService.addTimeLog(id, request, actorId);
    }

    @GetMapping("/{id}/timelogs/permissions")
    public Map<String, Boolean> getTimeLogPermissions(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return Map.of("canManage", issueService.canManageTimeLogs(id, actorId));
    }

    @GetMapping("/{id}/timelogs")
    public List<TimeLog> getTimeLogs(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return issueService.getTimeLogs(id, actorId);
    }

    @GetMapping("/{id}/audit")
    public List<TimeLogAudit> getIssueChangeAudits(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        Issue issue = issueService.getIssueById(id);
        authorizeProjectMutation(actorId, issue.getProjectId());
        return issueChangeAuditService != null
                ? issueChangeAuditService.getAudits(id) : Collections.emptyList();
    }

    @GetMapping("/{id}/timelogs/audit")
    public List<TimeLogAudit> getTimeLogAudits(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return issueService.getTimeLogAudits(id, actorId);
    }

    @PutMapping("/{id}/timelogs/{timeLogId}")
    public Issue updateTimeLog(
            @PathVariable String id,
            @PathVariable String timeLogId,
            @RequestBody TimeLogRequest request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return issueService.updateTimeLog(id, timeLogId, request, actorId);
    }

    @DeleteMapping("/{id}/timelogs/{timeLogId}")
    public Issue deleteTimeLog(
            @PathVariable String id,
            @PathVariable String timeLogId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return issueService.deleteTimeLog(id, timeLogId, actorId);
    }

    @PutMapping("/{id}/estimate")
    public Issue updateEstimate(
            @PathVariable String id,
            @RequestBody(required = false) EstimateRequest request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        Issue before = snapshotIssue(issueService.getIssueById(id));
        Integer original = request != null ? request.getOriginalEstimateMinutes() : null;
        Integer remaining = request != null ? request.getRemainingEstimateMinutes() : null;
        Issue after = issueService.updateEstimate(id, original, remaining, actorId);
        if (issueChangeAuditService != null) issueChangeAuditService.recordChanges(before, after, actorId);
        return after;
    }

    // =========================
    // ATTACHMENTS
    // =========================
    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Issue addAttachment(
            @PathVariable String id,
            @RequestParam("file") MultipartFile file,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        Issue updated = issueService.addAttachment(id, file, actorId);
        return filterAttachmentVisibility(updated, actorId);
    }

    @GetMapping("/{id}/attachments")
    public List<Attachment> getAttachments(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        return issueService.getAttachments(id, actorId);
    }

    @GetMapping("/{id}/attachments/{attachmentId}/download")
    public ResponseEntity<Resource> downloadAttachment(
            @PathVariable String id,
            @PathVariable String attachmentId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        IssueService.AttachmentDownloadResult result = issueService.getAttachmentResource(id, attachmentId, actorId);

        Attachment meta = result.getMetadata();
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (meta.getFileType() != null) {
            try {
                mediaType = MediaType.parseMediaType(meta.getFileType());
            } catch (Exception ignored) {
            }
        }

        String filename = meta.getOriginalFilename() != null ? meta.getOriginalFilename() : "attachment";
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentLength(meta.getFileSize())
                .body(result.getResource());
    }

    @DeleteMapping("/{id}/attachments/{attachmentId}")
    public Issue deleteAttachment(
            @PathVariable String id,
            @PathVariable String attachmentId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = requireActorId(authHeader);
        Issue updated = issueService.deleteAttachment(id, attachmentId, actorId);
        return filterAttachmentVisibility(updated, actorId);
    }
}