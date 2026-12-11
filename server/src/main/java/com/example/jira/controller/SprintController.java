package com.example.jira.controller;

import org.springframework.web.bind.annotation.CrossOrigin;
import com.example.jira.dto.SprintTimeTrackingResponse;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.Sprint;
import com.example.jira.model.User;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.SprintRepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.JwtService;
import com.example.jira.service.NotificationService;
import com.example.jira.service.WebSocketBroadcastService;
import com.example.jira.service.WebSocketOutboxService;
import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@CrossOrigin(origins = "*")
@RestController
@RequestMapping("/api/sprints")
public class SprintController {

    private final SprintRepository sprintRepository;
    private final IssueRepository issueRepository;
    private final WebSocketBroadcastService broadcastService;
    private final Projectrepository projectRepository;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final WebSocketOutboxService outboxService;
    private final NotificationService notificationService;

    public SprintController(
            SprintRepository sprintRepository,
            IssueRepository issueRepository) {
        this(sprintRepository, issueRepository, null, null, null, null, null, null);
    }

    public SprintController(
            SprintRepository sprintRepository,
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService) {
        this(sprintRepository, issueRepository, null, broadcastService, null, null, null, null);
    }

    public SprintController(
            SprintRepository sprintRepository,
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable Projectrepository projectRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable JwtService jwtService) {
        this(sprintRepository, issueRepository, projectRepository, broadcastService, jwtService, null, null, null);
    }

    public SprintController(
            SprintRepository sprintRepository,
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable Projectrepository projectRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable JwtService jwtService,
            @org.springframework.lang.Nullable UserRepository userRepository) {
        this(sprintRepository, issueRepository, projectRepository, broadcastService, jwtService,
                userRepository, null, null);
    }

    public SprintController(
            SprintRepository sprintRepository,
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable Projectrepository projectRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable JwtService jwtService,
            @org.springframework.lang.Nullable UserRepository userRepository,
            @org.springframework.lang.Nullable WebSocketOutboxService outboxService) {
        this(sprintRepository, issueRepository, projectRepository, broadcastService, jwtService,
                userRepository, outboxService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SprintController(
            SprintRepository sprintRepository,
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable Projectrepository projectRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable JwtService jwtService,
            @org.springframework.lang.Nullable UserRepository userRepository,
            @org.springframework.lang.Nullable WebSocketOutboxService outboxService,
            @org.springframework.lang.Nullable NotificationService notificationService) {
        this.sprintRepository = sprintRepository;
        this.issueRepository = issueRepository;
        this.projectRepository = projectRepository;
        this.broadcastService = broadcastService;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.outboxService = outboxService;
        this.notificationService = notificationService;
    }

    // =========================
    // CREATE SPRINT
    // =========================
    @PostMapping
    @Transactional
    public Sprint createSprint(
            @RequestBody Sprint sprint,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = extractActorId(authHeader);
        authorizeProjectMutation(sprint.getProjectId(), actorId);
        sprint.setId(null);
        sprint.setStatus("PLANNED");
        Sprint saved = sprintRepository.save(sprint);
        if (broadcastService != null) {
            recordSprintEvent("SPRINT_CREATED", saved, () -> broadcastService.broadcastSprintCreated(saved));
        }
        return saved;
    }

    // =========================
    // GET SPRINTS BY PROJECT
    // =========================
    @GetMapping("/project/{projectId}")
    public List<Sprint> getSprintsByProject(@PathVariable String projectId) {
        return sprintRepository.findByProjectId(projectId);
    }

    @GetMapping("/{id}/time-tracking")
    public SprintTimeTrackingResponse getSprintTimeTracking(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = extractActorId(authHeader);
        if (!ObjectId.isValid(id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid sprint ID");
        }

        Sprint sprint = sprintRepository.findById(new ObjectId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found"));
        authorizeProjectRead(sprint, actorId);
        List<Issue> issues = issueRepository.findBySprintId(sprint.getId());

        int totalLoggedMinutes = 0;
        Set<String> countedIssueIds = new HashSet<>();
        for (Issue issue : issues) {
            if (issue == null) {
                continue;
            }
            if (issue.getId() != null && !countedIssueIds.add(issue.getId())) {
                continue;
            }
            Set<String> countedTimeLogIds = new HashSet<>();
            for (var timeLog : issue.getTimeLogs()) {
                if (timeLog.getId() != null && !countedTimeLogIds.add(timeLog.getId())) {
                    continue;
                }
                try {
                    totalLoggedMinutes = Math.addExact(totalLoggedMinutes, timeLog.getTimeSpentMinutes());
                } catch (ArithmeticException e) {
                    throw new ResponseStatusException(
                            HttpStatus.INTERNAL_SERVER_ERROR,
                            "Sprint logged time exceeds the supported total",
                            e);
                }
            }
        }

        return new SprintTimeTrackingResponse(sprint.getId(), totalLoggedMinutes);
    }

    private String extractActorId(String authHeader) {
        if (authHeader == null || !authHeader.regionMatches(true, 0, "Bearer ", 0, 7)
                || jwtService == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }
        String token = authHeader.substring(7).trim();
        if (!jwtService.validateToken(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }
        String actorId = jwtService.extractUserId(token);
        if (!ObjectId.isValid(actorId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }
        User actor = userRepository == null ? null : userRepository.findById(new ObjectId(actorId)).orElse(null);
        if (actor == null || !actor.isActive()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Active user required");
        }
        return actorId;
    }

    private void authorizeProjectMutation(String projectId, String actorId) {
        if (projectRepository == null || !ObjectId.isValid(projectId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Project access is unavailable");
        }
        Project project = projectRepository.findById(new ObjectId(projectId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        User actor = userRepository.findById(new ObjectId(actorId)).orElse(null);
        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());
        boolean isOwner = actor != null && matchesProjectIdentity(project.getOwnerId(), actor);
        boolean isMember = actor != null && project.getMemberIds() != null
                && project.getMemberIds().stream().anyMatch(memberId -> matchesProjectIdentity(memberId, actor));
        if (!isAdmin && !isOwner && !isMember) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Project membership is required");
        }
    }

    private void authorizeProjectRead(Sprint sprint, String actorId) {
        if (projectRepository == null || !ObjectId.isValid(sprint.getProjectId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Project access is unavailable");
        }
        Project project = projectRepository.findById(new ObjectId(sprint.getProjectId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        User actor = userRepository.findById(new ObjectId(actorId)).orElse(null);
        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());
        boolean isOwner = actor != null && matchesProjectIdentity(project.getOwnerId(), actor);
        boolean isMember = actor != null && project.getMemberIds() != null
                && project.getMemberIds().stream().anyMatch(memberId -> matchesProjectIdentity(memberId, actor));
        if (!isAdmin && !isOwner && !isMember) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Project membership is required");
        }
    }

    private boolean matchesProjectIdentity(String projectIdentity, User user) {
        if (projectIdentity == null || user == null) {
            return false;
        }
        if (projectIdentity.equalsIgnoreCase(user.getId())) {
            return true;
        }
        return user.getEmail() != null && projectIdentity.equalsIgnoreCase(user.getEmail().trim());
    }

    private void notifySprintParticipants(Sprint sprint, String actorId, String eventType, String message) {
        if (notificationService == null || sprint == null || sprint.getProjectId() == null) {
            return;
        }

        Set<String> recipients = new LinkedHashSet<>();
        if (projectRepository != null && ObjectId.isValid(sprint.getProjectId())) {
            Project project = projectRepository.findById(new ObjectId(sprint.getProjectId())).orElse(null);
            if (project != null) {
                if (project.getOwnerId() != null) recipients.add(project.getOwnerId());
                if (project.getProjectManagerId() != null) recipients.add(project.getProjectManagerId());
                if (project.getMemberIds() != null) {
                    project.getMemberIds().stream()
                            .filter(memberId -> memberId != null && !memberId.isBlank())
                            .forEach(recipients::add);
                }
            }
        }

        List<Issue> sprintIssues = issueRepository.findBySprintId(sprint.getId());
        if (sprintIssues != null) {
            for (Issue issue : sprintIssues) {
                if (issue == null) continue;
                if (issue.getAssigneeId() != null && !issue.getAssigneeId().isBlank()) {
                    recipients.add(issue.getAssigneeId());
                }
                if (issue.getReporterId() != null && !issue.getReporterId().isBlank()) {
                    recipients.add(issue.getReporterId());
                }
            }
        }

        for (String recipientId : recipients) {
            notificationService.notify(recipientId, actorId, eventType, message, null, sprint.getProjectId());
        }
    }

    // =========================
    // START SPRINT
    // =========================
    @PutMapping("/{id}/start")
    @Transactional
    public Sprint startSprint(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        Sprint sprint = sprintRepository.findById(new ObjectId(id))
                .orElseThrow(() -> new RuntimeException("Sprint not found"));
        authorizeProjectMutation(sprint.getProjectId(), extractActorId(authHeader));

        boolean newlyStarted = !"ACTIVE".equalsIgnoreCase(sprint.getStatus());
        sprint.setStatus("ACTIVE");
        sprint.setStartDate(Instant.now());

        Sprint saved = sprintRepository.save(sprint);
        if (newlyStarted) {
            notifySprintParticipants(saved, extractActorId(authHeader), "SPRINT_STARTED",
                    "Sprint '" + saved.getName() + "' has started.");
        }
        if (broadcastService != null) {
            recordSprintEvent("SPRINT_UPDATED", saved, () -> broadcastService.broadcastSprintUpdated(saved));
        }
        return saved;
    }

    // =========================
    // COMPLETE SPRINT
    // =========================
    @PutMapping("/{id}/complete")
    @Transactional
    public Sprint completeSprint(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        Sprint sprint = sprintRepository.findById(new ObjectId(id))
                .orElseThrow(() -> new RuntimeException("Sprint not found"));
        authorizeProjectMutation(sprint.getProjectId(), extractActorId(authHeader));

        boolean newlyCompleted = !"COMPLETED".equalsIgnoreCase(sprint.getStatus());
        sprint.setStatus("COMPLETED");
        sprint.setEndDate(Instant.now());

        Sprint saved = sprintRepository.save(sprint);
        if (newlyCompleted) {
            notifySprintParticipants(saved, extractActorId(authHeader), "SPRINT_COMPLETED",
                    "Sprint '" + saved.getName() + "' has been completed.");
        }
        if (broadcastService != null) {
            recordSprintEvent("SPRINT_UPDATED", saved, () -> broadcastService.broadcastSprintUpdated(saved));
        }
        return saved;
    }

    // =========================
    // UPDATE SPRINT DETAILS
    // =========================
    @PutMapping("/{id}")
    @Transactional
    public Sprint updateSprint(
            @PathVariable String id,
            @RequestBody Sprint updated,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        Sprint sprint = sprintRepository.findById(new ObjectId(id))
                .orElseThrow(() -> new RuntimeException("Sprint not found"));
        authorizeProjectMutation(sprint.getProjectId(), extractActorId(authHeader));

        sprint.setName(updated.getName());
        sprint.setGoal(updated.getGoal());
        sprint.setStartDate(updated.getStartDate());
        sprint.setEndDate(updated.getEndDate());

        Sprint saved = sprintRepository.save(sprint);
        if (broadcastService != null) {
            recordSprintEvent("SPRINT_UPDATED", saved, () -> broadcastService.broadcastSprintUpdated(saved));
        }
        return saved;
    }

    // =========================
    // DELETE SPRINT
    // =========================
    @DeleteMapping("/{id}")
    @Transactional
    public void deleteSprint(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        Sprint sprint = sprintRepository.findById(new ObjectId(id)).orElse(null);
        String projectId = sprint != null ? sprint.getProjectId() : null;
        if (sprint == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sprint not found");
        }
        authorizeProjectMutation(projectId, extractActorId(authHeader));
        sprintRepository.deleteById(new ObjectId(id));
        if (broadcastService != null && projectId != null) {
            if (outboxService != null) {
                outboxService.recordSprintEvent(
                        "SPRINT_DELETED", projectId, deletedSprintPayload(id));
            } else {
                afterCommit(() -> broadcastService.broadcastSprintDeleted(projectId, id));
            }
        }
    }

    // =========================
    // ASSIGN ISSUE TO SPRINT
    // =========================
    @PutMapping("/{sprintId}/issues/{issueId}")
    @Transactional
    public Issue addIssueToSprint(
            @PathVariable String sprintId,
            @PathVariable String issueId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        Sprint sprint = sprintRepository.findById(new ObjectId(sprintId))
                .orElseThrow(() -> new RuntimeException("Sprint not found"));
        authorizeProjectMutation(sprint.getProjectId(), extractActorId(authHeader));

        Issue issue = issueRepository.findById(new ObjectId(issueId))
                .orElseThrow(() -> new RuntimeException("Issue not found"));
        if (!Objects.equals(issue.getProjectId(), sprint.getProjectId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Issue and sprint must belong to the same project");
        }

        if ("SUBTASK".equalsIgnoreCase(issue.getType())) {
            Issue parent = issueRepository.findById(new ObjectId(issue.getParentIssueId()))
                    .orElseThrow(() -> new RuntimeException("Parent issue not found"));
            if (!Objects.equals(parent.getSprintId(), sprintId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A subtask must use its parent issue's sprint"
                );
            }
        }

        issue.setUpdatedAt(Instant.now());
        issue.setSprintId(sprintId);

        Issue saved = issueRepository.save(issue);
        if (!"SUBTASK".equalsIgnoreCase(saved.getType())) {
            cascadeSprintToSubtasks(saved.getId(), sprintId);
        }
        if (broadcastService != null) {
            recordIssueEvent(saved, () -> broadcastService.broadcastIssueUpdated(saved));
            recordSprintEvent("SPRINT_UPDATED", sprint, () -> broadcastService.broadcastSprintUpdated(sprint));
        }
        return saved;
    }

    private void cascadeSprintToSubtasks(String parentIssueId, String sprintId) {
        List<Issue> subtasks = issueRepository.findByParentIssueId(parentIssueId);
        if (subtasks == null || subtasks.isEmpty()) {
            return;
        }

        for (Issue subtask : subtasks) {
            subtask.setSprintId(sprintId);
            subtask.setUpdatedAt(Instant.now());
            issueRepository.save(subtask);
            if (broadcastService != null) {
                recordIssueEvent(subtask, () -> broadcastService.broadcastIssueUpdated(subtask));
            }
        }
    }

    private void afterCommit(Runnable broadcast) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    broadcast.run();
                }
            });
        } else {
            broadcast.run();
        }
    }

    private void recordSprintEvent(String eventType, Sprint sprint, Runnable fallback) {
        if (outboxService != null) {
            outboxService.recordSprintEvent(eventType, sprint.getProjectId(), sprint);
        } else {
            afterCommit(fallback);
        }
    }

    private void recordIssueEvent(Issue issue, Runnable fallback) {
        if (outboxService != null) {
            outboxService.recordIssueEvent("ISSUE_UPDATED", issue.getProjectId(), issue);
        } else {
            afterCommit(fallback);
        }
    }

    private java.util.Map<String, String> deletedSprintPayload(String sprintId) {
        return java.util.Map.of("id", sprintId, "sprintId", sprintId);
    }
}
