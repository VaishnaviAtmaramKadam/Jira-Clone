
package com.example.jira.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.example.jira.dto.TimeLogRequest;
import com.example.jira.model.Attachment;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.TimeLog;
import com.example.jira.model.TimeLogAudit;
import com.example.jira.model.User;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.TimeLogAuditRepository;
import com.example.jira.repository.UserRepository;

@Service
@Transactional
public class IssueService {

    private static final Logger logger = LoggerFactory.getLogger(IssueService.class);

    private final IssueRepository issueRepository;
    private final Projectrepository projectRepository;
    private final TimeLogAuditRepository timeLogAuditRepository;
    private final WebSocketBroadcastService broadcastService;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;

    public IssueService(IssueRepository issueRepository) {
        this(issueRepository, null, null, null, null, null, null);
    }

    public IssueService(
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService) {
        this(issueRepository, broadcastService, null, null, null, null, null);
    }

    public IssueService(
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable NotificationService notificationService,
            @org.springframework.lang.Nullable UserRepository userRepository) {
        this(issueRepository, broadcastService, notificationService, userRepository, null, null, null);
    }

    public IssueService(
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable NotificationService notificationService,
            @org.springframework.lang.Nullable UserRepository userRepository,
            @org.springframework.lang.Nullable Projectrepository projectRepository,
            @org.springframework.lang.Nullable TimeLogAuditRepository timeLogAuditRepository) {
        this(issueRepository, broadcastService, notificationService, userRepository,
                projectRepository, timeLogAuditRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public IssueService(
            IssueRepository issueRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable NotificationService notificationService,
            @org.springframework.lang.Nullable UserRepository userRepository,
            @org.springframework.lang.Nullable Projectrepository projectRepository,
            @org.springframework.lang.Nullable TimeLogAuditRepository timeLogAuditRepository,
            @org.springframework.lang.Nullable FileStorageService fileStorageService) {
        this.issueRepository = issueRepository;
        this.broadcastService = broadcastService;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.timeLogAuditRepository = timeLogAuditRepository;
        this.fileStorageService = fileStorageService;
    }

    private Issue getIssue(String id) {
        if (id == null || !ObjectId.isValid(id)) {
            throw new IllegalArgumentException("Invalid issue ID");
        }
        return issueRepository.findById(new ObjectId(id))
                .orElseThrow(() -> new IllegalArgumentException("Issue not found: " + id));
    }

    private boolean isDone(Issue issue) {
        return issue.getStatus() != null
                && issue.getStatus().trim().equalsIgnoreCase("DONE");
    }

    private boolean isStartingStatus(String status) {
        if (status == null) return false;

        String normalized = status.trim().toUpperCase()
                .replace(" ", "_").replace("-", "_");

        return normalized.equals("IN_PROGRESS")
                || normalized.equals("IN_REVIEW")
                || normalized.equals("IN_DEVELOPMENT");
    }

    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "TODO", "IN_PROGRESS", "IN_REVIEW", "IN DEVELOPMENT", "DONE"
    );

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) return "TODO";

        String normalized = status.trim().toUpperCase()
                .replace(" ", "_").replace("-", "_");

        if (!ALLOWED_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException(
                    "Invalid issue status: '" + status
                    + "'. Allowed statuses: TODO, IN_PROGRESS, DONE");
        }

        return normalized.equals("IN_DEVELOPMENT") || normalized.equals("IN_REVIEW")
                ? "IN_PROGRESS" : normalized;
    }

    public Issue createIssue(Issue issue) {
        return createIssue(issue, null);
    }

    public Issue createIssue(Issue issue, String actorId) {
        if (issue.getTitle() == null || issue.getTitle().isBlank()) {
            throw new IllegalArgumentException("Task title is required");
        }

        if ("SUBTASK".equalsIgnoreCase(issue.getType())) {
            if (issue.getParentIssueId() == null || issue.getParentIssueId().isBlank()) {
                throw new IllegalArgumentException("A subtask cannot exist without a parent task");
            }

            Issue parent = getIssue(issue.getParentIssueId());

            if ("SUBTASK".equalsIgnoreCase(parent.getType())) {
                throw new IllegalArgumentException("A subtask cannot be a parent of another subtask");
            }

            issue.setProjectId(parent.getProjectId());
            issue.setSprintId(parent.getSprintId());
        } else if (issue.getParentIssueId() != null && !issue.getParentIssueId().isBlank()) {
            throw new IllegalArgumentException("Only SUBTASK type can have a parent");
        }

        issue.setDependencyIssueIds(new ArrayList<>());

        if (issue.getStatus() == null || issue.getStatus().isBlank()) {
            issue.setStatus("TODO");
        } else {
            issue.setStatus(normalizeStatus(issue.getStatus()));
        }

        if (issue.getOriginalEstimateMinutes() > 0
                && issue.getRemainingEstimateMinutes() == 0) {
            issue.setRemainingEstimateMinutes(issue.getOriginalEstimateMinutes());
        }

        issue.setCreatedAt(Instant.now());
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);

        if (broadcastService != null) {
            broadcastService.broadcastIssueCreated(saved);
        }

        if (notificationService != null
                && saved.getAssigneeId() != null
                && !saved.getAssigneeId().isBlank()) {
            String issueKey = saved.getKey() != null
                    ? saved.getKey() : ("ISSUE-" + saved.getId());
            String effectiveActor = actorId != null && !actorId.isBlank()
                    ? actorId : saved.getReporterId();

            notificationService.notify(
                    saved.getAssigneeId(), effectiveActor, "ISSUE_ASSIGNED",
                    "You were assigned to issue " + issueKey + ": " + saved.getTitle(),
                    saved.getId(), saved.getProjectId());
        }

        return saved;
    }

    public List<Issue> getIssuesByProject(String projectId) {
        return issueRepository.findByProjectId(projectId);
    }

    public Issue getIssueById(String id) {
        return getIssue(id);
    }

    public List<Issue> getSubtasks(String parentId) {
        Issue parent = getIssue(parentId);

        if ("SUBTASK".equalsIgnoreCase(parent.getType())) {
            throw new IllegalArgumentException("A subtask cannot contain other subtasks");
        }

        return issueRepository.findByParentIssueId(parentId);
    }

    public Issue createSubtask(String parentId, Issue subtask) {
        return createSubtask(parentId, subtask, null);
    }

    public Issue createSubtask(String parentId, Issue subtask, String actorId) {
        subtask.setType("SUBTASK");
        subtask.setParentIssueId(parentId);
        return createIssue(subtask, actorId);
    }

    public Issue updateIssue(String id, Issue updated) {
        return updateIssue(id, updated, null);
    }

    public Issue updateIssue(String id, Issue updated, String actorId) {
        Issue issue = getIssue(id);

        String oldAssignee = issue.getAssigneeId();
        String oldStatus = issue.getStatus();
        int oldCommentCount = issue.getComments() != null ? issue.getComments().size() : 0;
        String oldTitle = issue.getTitle();
        String oldDesc = issue.getDescription();
        String oldPriority = issue.getPriority();

        if (updated.getTitle() != null) issue.setTitle(updated.getTitle());
        if (updated.getDescription() != null) issue.setDescription(updated.getDescription());
        if (updated.getPriority() != null) issue.setPriority(updated.getPriority());
        if (updated.getAssigneeId() != null) issue.setAssigneeId(updated.getAssigneeId());
        if (updated.getReporterId() != null) issue.setReporterId(updated.getReporterId());
        if (updated.isDueDateExplicitlySet()) {
            issue.setDueDate(updated.getDueDate());
        }

        String oldSprintId = issue.getSprintId();
        boolean sprintChanged = false;

        if (updated.isSprintIdExplicitlySet() || updated.getSprintId() != null) {
            String newSprintId = updated.getSprintId() != null && updated.getSprintId().isBlank()
                    ? null : updated.getSprintId();

            if ("SUBTASK".equalsIgnoreCase(issue.getType())) {
                Issue parent = getIssue(issue.getParentIssueId());
                newSprintId = parent.getSprintId();
            }

            if (!Objects.equals(oldSprintId, newSprintId)) {
                issue.setSprintId(newSprintId);
                sprintChanged = true;
            }
        }

        if (updated.getType() != null && !"SUBTASK".equalsIgnoreCase(issue.getType())) {
            issue.setType(updated.getType());
        }

        if (updated.getOrder() >= 0) issue.setOrder(updated.getOrder());
        if (updated.getComments() != null) issue.setComments(updated.getComments());

        if (updated.getStatus() != null && !updated.getStatus().isBlank()) {
            String normalizedStatus = normalizeStatus(updated.getStatus());
            validateStatusChange(issue, normalizedStatus);
            issue.setStatus(normalizedStatus);
        }

        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);

        if (broadcastService != null) broadcastService.broadcastIssueUpdated(saved);

        if (sprintChanged && saved.getId() != null
                && !"SUBTASK".equalsIgnoreCase(saved.getType())) {
            cascadeSprintToSubtasks(saved.getId(), saved.getSprintId());
        }

        if (notificationService != null) {
            triggerUpdateNotifications(oldAssignee, oldStatus, oldCommentCount,
                    oldTitle, oldDesc, oldPriority, saved, actorId);
        }

        return saved;
    }

    private void triggerUpdateNotifications(
            String oldAssignee, String oldStatus, int oldCommentCount,
            String oldTitle, String oldDesc, String oldPriority,
            Issue saved, String actorId) {

        Set<String> alreadyNotified = new HashSet<>();
        String issueKey = saved.getKey() != null ? saved.getKey() : ("ISSUE-" + saved.getId());

        String newAssignee = saved.getAssigneeId();
        if (newAssignee != null && !newAssignee.isBlank()
                && !newAssignee.equalsIgnoreCase(oldAssignee)) {
            notificationService.notify(newAssignee, actorId, "ISSUE_ASSIGNED",
                    "You were assigned to issue " + issueKey + ": " + saved.getTitle(),
                    saved.getId(), saved.getProjectId());
            alreadyNotified.add(newAssignee.trim());
        }

        String newStatus = saved.getStatus();
        if (newStatus != null && !newStatus.equalsIgnoreCase(oldStatus)) {
            notifyInterestedParties(saved, actorId, "ISSUE_STATUS_CHANGED",
                    "Issue " + issueKey + " status changed to " + newStatus, alreadyNotified);

            boolean wasDone = oldStatus != null && oldStatus.trim().equalsIgnoreCase("DONE");
            boolean isNowDone = newStatus.trim().equalsIgnoreCase("DONE");

            if (!wasDone && isNowDone) notifyUnblockedDependentTasks(saved, actorId);
        }

        int newCommentCount = saved.getComments() != null ? saved.getComments().size() : 0;

        if (newCommentCount > oldCommentCount && saved.getComments() != null) {
            List<String> newComments = saved.getComments().subList(oldCommentCount, newCommentCount);

            for (String commentStr : newComments) {
                checkAndNotifyMentions(commentStr, saved, actorId, issueKey, alreadyNotified);
            }

            notifyInterestedParties(saved, actorId, "ISSUE_COMMENTED",
                    "New comment on issue " + issueKey + ": " + saved.getTitle(), alreadyNotified);
        }

        if (alreadyNotified.isEmpty()) {
            boolean titleChanged = oldTitle != null && !oldTitle.equals(saved.getTitle());
            boolean descChanged = oldDesc != null && !oldDesc.equals(saved.getDescription());
            boolean prioChanged = oldPriority != null && !oldPriority.equals(saved.getPriority());

            if (titleChanged || descChanged || prioChanged) {
                notifyInterestedParties(saved, actorId, "ISSUE_UPDATED",
                        "Issue " + issueKey + " was updated", alreadyNotified);
            }
        }
    }

    private void notifyInterestedParties(
            Issue issue, String actorId, String type, String message,
            Set<String> alreadyNotified) {

        List<String> recipients = new ArrayList<>();

        if (issue.getAssigneeId() != null && !issue.getAssigneeId().isBlank()) {
            recipients.add(issue.getAssigneeId().trim());
        }

        if (issue.getReporterId() != null && !issue.getReporterId().isBlank()) {
            recipients.add(issue.getReporterId().trim());
        }

        for (String recipient : recipients) {
            if (!alreadyNotified.contains(recipient)) {
                notificationService.notify(recipient, actorId, type, message,
                        issue.getId(), issue.getProjectId());
                alreadyNotified.add(recipient);
            }
        }
    }

    private void checkAndNotifyMentions(
            String text, Issue issue, String actorId,
            String issueKey, Set<String> alreadyNotified) {

        if (text == null || !text.contains("@") || userRepository == null) return;

        java.util.regex.Pattern mentionPattern =
                java.util.regex.Pattern.compile("@([a-zA-Z0-9_.-]+)");
        java.util.regex.Matcher matcher = mentionPattern.matcher(text);

        List<User> allUsers = null;

        while (matcher.find()) {
            String mention = matcher.group(1).trim().toLowerCase();
            if (mention.isBlank()) continue;

            if (allUsers == null) allUsers = userRepository.findAll();

            for (User user : allUsers) {
                if (user.getId() == null || alreadyNotified.contains(user.getId())) continue;

                boolean matches =
                        (user.getEmail() != null && user.getEmail().toLowerCase().contains(mention))
                        || (user.getName() != null
                        && user.getName().toLowerCase().replace(" ", "").contains(mention))
                        || user.getId().equalsIgnoreCase(mention);

                if (matches) {
                    notificationService.notify(user.getId(), actorId, "USER_MENTIONED",
                            "You were mentioned in a comment on issue " + issueKey,
                            issue.getId(), issue.getProjectId());
                    alreadyNotified.add(user.getId());
                }
            }
        }
    }

    private void notifyUnblockedDependentTasks(Issue completedTask, String actorId) {
        if (completedTask == null || completedTask.getId() == null
                || notificationService == null) return;

        List<Issue> dependentTasks =
                issueRepository.findByDependencyIssueIdsContaining(completedTask.getId());

        if (dependentTasks == null || dependentTasks.isEmpty()) return;

        String completedKey = completedTask.getKey() != null
                ? completedTask.getKey() : ("ISSUE-" + completedTask.getId());

        for (Issue dependent : dependentTasks) {
            if (dependent == null || isDone(dependent)) continue;

            boolean allDone = true;
            List<String> depIds = dependent.getDependencyIssueIds();

            if (depIds != null && !depIds.isEmpty()) {
                for (String depId : depIds) {
                    if (depId == null || depId.isBlank()
                            || depId.equals(completedTask.getId())) continue;

                    try {
                        Issue blocker = getIssue(depId);
                        if (!isDone(blocker)) {
                            allDone = false;
                            break;
                        }
                    } catch (RuntimeException e) {
                        logger.warn("Unable to verify blocker {}; suppressing TASK_UNBLOCKED notification",
                                depId, e);
                        allDone = false;
                        break;
                    }
                }
            }

            if (allDone) {
                String depKey = dependent.getKey() != null
                        ? dependent.getKey() : ("ISSUE-" + dependent.getId());
                String message = "Blocking task " + completedKey
                        + " is completed. Task " + depKey + " is now unblocked.";

                Set<String> recipients = new LinkedHashSet<>();

                if (dependent.getAssigneeId() != null && !dependent.getAssigneeId().isBlank()) {
                    recipients.add(dependent.getAssigneeId().trim());
                }
                if (dependent.getReporterId() != null && !dependent.getReporterId().isBlank()) {
                    recipients.add(dependent.getReporterId().trim());
                }

                for (String recipient : recipients) {
                    notificationService.notify(recipient, actorId, "TASK_UNBLOCKED",
                            message, dependent.getId(), dependent.getProjectId());
                }
            }
        }
    }

    private void cascadeSprintToSubtasks(String parentIssueId, String sprintId) {
        List<Issue> subtasks = issueRepository.findByParentIssueId(parentIssueId);

        if (subtasks != null && !subtasks.isEmpty()) {
            for (Issue subtask : subtasks) {
                subtask.setSprintId(sprintId);
                subtask.setUpdatedAt(Instant.now());
                issueRepository.save(subtask);

                if (broadcastService != null) {
                    broadcastService.broadcastIssueUpdated(subtask);
                }
            }
        }
    }

    private void validateStatusChange(Issue issue, String newStatus) {
        if (isStartingStatus(newStatus) && issue.getDependencyIssueIds() != null) {
            for (String dependencyId : issue.getDependencyIssueIds()) {
                Issue dependency = getIssue(dependencyId);

                if (!isDone(dependency)) {
                    throw new IllegalArgumentException(
                            "Cannot start this task. Blocking task "
                            + dependency.getTitle() + " is not completed.");
                }
            }
        }

        if ("DONE".equalsIgnoreCase(newStatus.trim())) {
            if (issue.getDependencyIssueIds() != null) {
                for (String dependencyId : issue.getDependencyIssueIds()) {
                    Issue dependency = getIssue(dependencyId);

                    if (!isDone(dependency)) {
                        throw new IllegalArgumentException(
                                "Cannot complete this task. Blocking task "
                                + dependency.getTitle() + " is not completed.");
                    }
                }
            }

            List<Issue> subtasks = issueRepository.findByParentIssueId(issue.getId());
            List<String> incomplete = new ArrayList<>();

            for (Issue subtask : subtasks) {
                if (!isDone(subtask)) incomplete.add(subtask.getTitle());
            }

            if (!incomplete.isEmpty()) {
                throw new IllegalArgumentException(
                        "Cannot complete parent task. Incomplete subtasks: "
                        + String.join(", ", incomplete));
            }
        }
    }

    public Issue updateDependencies(String issueId, List<String> dependencyIds) {
        Issue issue = getIssue(issueId);

        if (dependencyIds == null) dependencyIds = new ArrayList<>();

        Set<String> uniqueIds = new LinkedHashSet<>(dependencyIds);

        if (uniqueIds.contains(issueId)) {
            throw new IllegalArgumentException("A task cannot depend on itself");
        }

        for (String dependencyId : uniqueIds) {
            if (dependencyId == null || !ObjectId.isValid(dependencyId)) {
                throw new IllegalArgumentException("Invalid dependency ID");
            }

            Issue dependency = getIssue(dependencyId);

            if (!Objects.equals(issue.getProjectId(), dependency.getProjectId())) {
                throw new IllegalArgumentException("Dependencies must belong to the same project");
            }

            Set<String> visited = new HashSet<>();

            if (hasPathTo(dependencyId, issueId, visited)) {
                throw new IllegalArgumentException("Circular dependency detected");
            }
        }

        issue.setDependencyIssueIds(new ArrayList<>(uniqueIds));
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);
        if (broadcastService != null) broadcastService.broadcastIssueUpdated(saved);

        return saved;
    }

    private boolean hasPathTo(String currentId, String targetId, Set<String> visited) {
        if (currentId.equals(targetId)) return true;
        if (!visited.add(currentId)) return false;

        Issue current = getIssue(currentId);

        for (String nextId : current.getDependencyIssueIds()) {
            if (hasPathTo(nextId, targetId, visited)) return true;
        }

        return false;
    }

    public List<Issue> getDependencies(String issueId) {
        Issue issue = getIssue(issueId);
        List<String> depIds = issue.getDependencyIssueIds();

        if (depIds == null || depIds.isEmpty()) return Collections.emptyList();

        List<ObjectId> objectIds = depIds.stream()
                .filter(id -> id != null && ObjectId.isValid(id))
                .map(ObjectId::new)
                .toList();

        return issueRepository.findAllById(objectIds);
    }

    public List<Issue> getDependentIssues(String issueId) {
        getIssue(issueId);
        return issueRepository.findByDependencyIssueIdsContaining(issueId);
    }

    public List<Issue> getBlockedTasks(String completedIssueId) {
        Issue completed = getIssue(completedIssueId);

        if (!isDone(completed)) {
            throw new IllegalArgumentException("The blocking task is not completed yet");
        }

        return issueRepository.findByDependencyIssueIdsContaining(completedIssueId);
    }

    public void deleteIssue(String id) {
        Issue issue = getIssue(id);

        if (!issueRepository.findByParentIssueId(id).isEmpty()) {
            throw new IllegalArgumentException("Delete or reassign subtasks before deleting parent");
        }

        if (issue.getAttachments() != null && !issue.getAttachments().isEmpty()) {
            if (fileStorageService == null) {
                throw new IllegalStateException(
                        "Cannot delete issue attachments: file storage service is unavailable");
            }

            for (Attachment attachment : issue.getAttachments()) {
                try {
                    fileStorageService.deleteAttachment(attachment.getStoredFilename());
                } catch (Exception e) {
                    throw new IllegalStateException(
                            "Failed to delete attachment '" + attachment.getOriginalFilename()
                                    + "'. The issue was not deleted. Please retry.",
                            e);
                }
            }
        }

        String projectId = issue.getProjectId();
        issueRepository.deleteById(issue.getObjectId());

        if (broadcastService != null) {
            broadcastService.broadcastIssueDeleted(projectId, id);
        }
    }

    // PROJECT & AUTHORIZATION HELPERS

    private Project getProject(String projectId) {
        if (projectRepository == null || projectId == null || !ObjectId.isValid(projectId)) {
            return null;
        }

        return projectRepository.findById(new ObjectId(projectId)).orElse(null);
    }

    private boolean isAuthorized(String actorId, Issue issue, Project project) {
        if (actorId == null || actorId.isBlank()) return false;

        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null) : null;

        if (actor != null && "ADMIN".equalsIgnoreCase(actor.getRole())) return true;

        String actorEmail = actor != null && actor.getEmail() != null
                ? actor.getEmail().trim() : "";

        if (project != null) {
            boolean isOwner = project.getOwnerId() != null
                    && (project.getOwnerId().equalsIgnoreCase(actorId)
                    || (!actorEmail.isEmpty()
                    && project.getOwnerId().equalsIgnoreCase(actorEmail)));

            if (isOwner) return true;

            if (project.getMemberIds() != null) {
                boolean isMember = project.getMemberIds().stream()
                        .anyMatch(memberId -> memberId != null
                        && (memberId.equalsIgnoreCase(actorId)
                        || (!actorEmail.isEmpty()
                        && memberId.equalsIgnoreCase(actorEmail))));

                if (isMember) return true;
            }
        }

        if (issue != null) {
            boolean isAssignee = issue.getAssigneeId() != null
                    && (issue.getAssigneeId().equalsIgnoreCase(actorId)
                    || (!actorEmail.isEmpty()
                    && issue.getAssigneeId().equalsIgnoreCase(actorEmail)));

            boolean isReporter = issue.getReporterId() != null
                    && (issue.getReporterId().equalsIgnoreCase(actorId)
                    || (!actorEmail.isEmpty()
                    && issue.getReporterId().equalsIgnoreCase(actorEmail)));

            return isAssignee || isReporter;
        }

        return false;
    }

    private boolean isProjectAttachmentManagerOrMember(String actorId, Issue issue, Project project) {
        if (actorId == null || actorId.isBlank()) return false;

        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null) : null;

        if (actor != null && "ADMIN".equalsIgnoreCase(actor.getRole())) return true;

        String actorEmail = actor != null && actor.getEmail() != null
                ? actor.getEmail().trim() : "";

        if (project == null) return false;

        boolean isOwner = project.getOwnerId() != null
                && (project.getOwnerId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty()
                && project.getOwnerId().equalsIgnoreCase(actorEmail)));
        boolean isProjectManager = project.getProjectManagerId() != null
                && (project.getProjectManagerId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty()
                && project.getProjectManagerId().equalsIgnoreCase(actorEmail)));
        if (isOwner || isProjectManager) return true;

        return project.getMemberIds() != null && project.getMemberIds().stream()
                .anyMatch(memberId -> memberId != null
                        && (memberId.equalsIgnoreCase(actorId)
                        || (!actorEmail.isEmpty()
                        && memberId.equalsIgnoreCase(actorEmail))));
    }

    private boolean isAttachmentUploader(String actorId, Attachment attachment) {
        if (actorId == null || actorId.isBlank() || attachment == null
                || attachment.getUploaderId() == null) return false;

        if (attachment.getUploaderId().equalsIgnoreCase(actorId)) return true;

        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null) : null;
        return actor != null && actor.getEmail() != null
                && attachment.getUploaderId().equalsIgnoreCase(actor.getEmail().trim());
    }

    private boolean isAttachmentUploadAuthorized(String actorId, Issue issue, Project project) {
        if (isProjectAttachmentManagerOrMember(actorId, issue, project)) return true;
        if (actorId == null || actorId.isBlank() || issue == null
                || issue.getAssigneeId() == null) return false;

        if (issue.getAssigneeId().equalsIgnoreCase(actorId)) return true;
        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null) : null;
        return actor != null && actor.getEmail() != null
                && issue.getAssigneeId().equalsIgnoreCase(actor.getEmail().trim());
    }

    private boolean isAttachmentEditAuthorized(String actorId, Issue issue, Project project) {
        if (actorId == null || actorId.isBlank()) return false;
        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null) : null;
        if (actor != null && "ADMIN".equalsIgnoreCase(actor.getRole())) return true;
        String actorEmail = actor != null && actor.getEmail() != null ? actor.getEmail().trim() : "";
        boolean isAssignee = issue != null && issue.getAssigneeId() != null
                && (issue.getAssigneeId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty() && issue.getAssigneeId().equalsIgnoreCase(actorEmail)));
        boolean isProjectManager = project != null && project.getProjectManagerId() != null
                && (project.getProjectManagerId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty() && project.getProjectManagerId().equalsIgnoreCase(actorEmail)));
        boolean isProjectOwner = project != null && project.getOwnerId() != null
                && (project.getOwnerId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty() && project.getOwnerId().equalsIgnoreCase(actorEmail)));
        return isAssignee || isProjectManager || isProjectOwner;
    }

    private boolean canAccessAttachment(String actorId, Issue issue, Project project,
            Attachment attachment) {
        return isProjectAttachmentManagerOrMember(actorId, issue, project)
                || (isIssueAssignee(actorId, issue) && isAttachmentUploader(actorId, attachment));
    }

    private boolean isIssueAssignee(String actorId, Issue issue) {
        if (actorId == null || actorId.isBlank() || issue == null
                || issue.getAssigneeId() == null) return false;
        if (issue.getAssigneeId().equalsIgnoreCase(actorId)) return true;
        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null) : null;
        return actor != null && actor.getEmail() != null
                && issue.getAssigneeId().equalsIgnoreCase(actor.getEmail().trim());
    }

    private boolean isTimeLogModifierAuthorized(
            String actorId, Issue issue, Project project) {
        if (actorId == null || actorId.isBlank() || issue == null) return false;

        if (userRepository != null && ObjectId.isValid(actorId)
                && userRepository.findById(new ObjectId(actorId)).isEmpty()) {
            return false;
        }

        User actor = userRepository != null && ObjectId.isValid(actorId)
                ? userRepository.findById(new ObjectId(actorId)).orElse(null) : null;

        String actorEmail = actor != null && actor.getEmail() != null
                ? actor.getEmail().trim() : "";

        boolean isProjectManager = project != null
                && project.getProjectManagerId() != null
                && (project.getProjectManagerId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty()
                && project.getProjectManagerId().equalsIgnoreCase(actorEmail)));

        boolean isAssignee = issue.getAssigneeId() != null
                && (issue.getAssigneeId().equalsIgnoreCase(actorId)
                || (!actorEmail.isEmpty()
                && issue.getAssigneeId().equalsIgnoreCase(actorEmail)));

        // Work logs can be edited/deleted only by the issue assignee or
        // the explicitly assigned project manager. The assignee may manage
        // every work log on the issue, not only logs they originally created.
        return isAssignee || isProjectManager;
    }

    public boolean canManageTimeLogs(String issueId, String actorId) {
        if (actorId == null || actorId.isBlank()) return false;
        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());
        return isTimeLogModifierAuthorized(actorId, issue, project);
    }

    // TIME TRACKING & WORKLOGS

    @Transactional
    public Issue addTimeLog(String issueId, TimeLogRequest request, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        if (request == null) {
            throw new IllegalArgumentException("Time log request is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        User actor = null;

        if (userRepository != null && ObjectId.isValid(actorId)) {
            actor = userRepository.findById(new ObjectId(actorId)).orElse(null);

            if (actor == null) {
                throw new SecurityException("Forbidden: user not found");
            }
        }

        String normalizedActorId = actorId.trim();
        String actorEmail = actor != null && actor.getEmail() != null
                ? actor.getEmail().trim() : "";

        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());

        boolean isProjectOwner = project != null && project.getOwnerId() != null
                && (project.getOwnerId().trim().equalsIgnoreCase(normalizedActorId)
                || (!actorEmail.isEmpty()
                && project.getOwnerId().trim().equalsIgnoreCase(actorEmail)));

        boolean isAssignee = issue.getAssigneeId() != null
                && (issue.getAssigneeId().trim().equalsIgnoreCase(normalizedActorId)
                || (!actorEmail.isEmpty()
                && issue.getAssigneeId().trim().equalsIgnoreCase(actorEmail)));

        logger.info(
                "TIMELOG AUTH CHECK: actorId={}, actorEmail={}, projectId={}, ownerId={}, isAdmin={}, isProjectOwner={}, isAssignee={}",
                normalizedActorId, actorEmail, issue.getProjectId(),
                project != null ? project.getOwnerId() : "PROJECT_NOT_FOUND",
                isAdmin, isProjectOwner, isAssignee);

        if (!isAdmin && !isProjectOwner && !isAssignee) {
            throw new SecurityException(
                    "Forbidden: only the issue assignee, project owner, or admin can add time logs");
        }

        if (request.getTimeSpentMinutes() <= 0) {
            throw new IllegalArgumentException("Time spent must be greater than 0 minutes");
        }

        if (request.getDescription() == null || request.getDescription().trim().isBlank()) {
            throw new IllegalArgumentException("Description is required");
        }

        if (request.getDescription().length() > 2000) {
            throw new IllegalArgumentException("Description cannot exceed 2000 characters");
        }

        String workDate = request.getWorkDate();
        java.time.LocalDate logDate;

        if (workDate == null || workDate.isBlank()) {
            logDate = java.time.LocalDate.now();
        } else {
            try {
                logDate = java.time.LocalDate.parse(workDate);
            } catch (java.time.format.DateTimeParseException e) {
                throw new IllegalArgumentException(
                        "Invalid workDate format. Expected YYYY-MM-DD");
            }

            if (logDate.isAfter(java.time.LocalDate.now())) {
                throw new IllegalArgumentException("Work date cannot be in the future");
            }
        }

        String effectiveUserId = normalizedActorId;
        String effectiveUserName = null;

        if (actor != null) {
            effectiveUserName = actor.getName() != null && !actor.getName().isBlank()
                    ? actor.getName() : actor.getEmail();
        }

        if (effectiveUserName == null || effectiveUserName.isBlank()) {
            effectiveUserName = request.getUserName() != null
                    && !request.getUserName().isBlank()
                    ? request.getUserName() : effectiveUserId;
        }

        TimeLog log = new TimeLog(
                effectiveUserId,
                effectiveUserName,
                request.getTimeSpentMinutes(),
                request.getDescription().trim(),
                logDate.toString());

        String requestedMode = request.getRemainingEstimateMode();

        if (requestedMode != null && !requestedMode.isBlank()) {
            try {
                log.setRemainingEstimateMode(
                        TimeLog.RemainingEstimateMode.valueOf(requestedMode.trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) {
            }
        }

        if (request.getRemainingEstimateMinutes() != null) {
            log.setCustomRemainingEstimateMinutes(request.getRemainingEstimateMinutes());
        }

        issue.getTimeLogs().add(log);
        issue.setTimeSpentMinutes(
                issue.getTimeSpentMinutes() + request.getTimeSpentMinutes());

        if (request.getRemainingEstimateMinutes() != null
                && request.getRemainingEstimateMinutes() >= 0) {
            issue.setRemainingEstimateMinutes(request.getRemainingEstimateMinutes());
        } else if (issue.getRemainingEstimateMinutes() > 0) {
            issue.setRemainingEstimateMinutes(
                    Math.max(0, issue.getRemainingEstimateMinutes()
                    - request.getTimeSpentMinutes()));
        }

        issue.setUpdatedAt(Instant.now());

        if (timeLogAuditRepository != null) {
            String newModeStr = log.getRemainingEstimateMode() != null
                    ? log.getRemainingEstimateMode().name() : requestedMode;

            TimeLogAudit audit = new TimeLogAudit(
                    log.getId(), issue.getId(), "CREATE",
                    effectiveUserId, effectiveUserName,
                    null, null, null,
                    log.getTimeSpentMinutes(), log.getDescription(), log.getWorkDate(),
                    null, null, newModeStr, log.getCustomRemainingEstimateMinutes());

            timeLogAuditRepository.save(audit);
        }

        Issue saved = issueRepository.save(issue);

        if (broadcastService != null) {
            broadcastService.broadcastIssueUpdated(saved);
        }

        return saved;
    }

    public List<TimeLog> getTimeLogs(String issueId, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        if (!isAuthorized(actorId, issue, project)) {
            throw new SecurityException("Forbidden: insufficient permissions to view time logs");
        }

        return issue.getTimeLogs();
    }

    public List<TimeLogAudit> getTimeLogAudits(String issueId, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        if (!isAuthorized(actorId, issue, project)) {
            throw new SecurityException(
                    "Forbidden: insufficient permissions to view time log audit history");
        }

        if (timeLogAuditRepository == null) return Collections.emptyList();

        return timeLogAuditRepository.findByIssueIdOrderByTimestampDesc(issueId);
    }

    @Transactional
    public Issue updateTimeLog(
            String issueId, String timeLogId, TimeLogRequest request, String actorId) {
        if (timeLogId == null || timeLogId.isBlank()) {
            throw new IllegalArgumentException("Time log ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        TimeLog foundLog = null;

        for (TimeLog log : issue.getTimeLogs()) {
            if (timeLogId.equals(log.getId())) {
                foundLog = log;
                break;
            }
        }

        if (foundLog == null) {
            throw new IllegalArgumentException("Time log not found: " + timeLogId);
        }

        if (!isTimeLogModifierAuthorized(actorId, issue, project)) {
            throw new SecurityException(
                    "Forbidden: only the issue assignee or project manager can modify this work log");
        }

        if (request == null || request.getTimeSpentMinutes() <= 0) {
            throw new IllegalArgumentException("Time spent must be greater than 0 minutes");
        }

        if (request.getDescription() == null || request.getDescription().trim().isBlank()) {
            throw new IllegalArgumentException("Description is required");
        }

        if (request.getDescription().length() > 2000) {
            throw new IllegalArgumentException("Description cannot exceed 2000 characters");
        }

        String workDate = request.getWorkDate();
        java.time.LocalDate logDate;

        if (workDate == null || workDate.isBlank()) {
            logDate = java.time.LocalDate.now();
        } else {
            try {
                logDate = java.time.LocalDate.parse(workDate);
            } catch (java.time.format.DateTimeParseException e) {
                throw new IllegalArgumentException(
                        "Invalid workDate format. Expected YYYY-MM-DD");
            }

            if (logDate.isAfter(java.time.LocalDate.now())) {
                throw new IllegalArgumentException("Work date cannot be in the future");
            }
        }

        int oldTimeSpent = foundLog.getTimeSpentMinutes();
        String oldDescription = foundLog.getDescription();
        String oldWorkDate = foundLog.getWorkDate();
        String oldRemainingEstimateMode = foundLog.getRemainingEstimateMode() != null
                ? foundLog.getRemainingEstimateMode().name() : null;
        Integer oldCustomRemainingEstimate = foundLog.getCustomRemainingEstimateMinutes();

        int newTimeSpent = request.getTimeSpentMinutes();

        foundLog.setTimeSpentMinutes(newTimeSpent);
        foundLog.setDescription(request.getDescription().trim());
        foundLog.setWorkDate(logDate.toString());

        String newRemainingEstimateModeStr = request.getRemainingEstimateMode();

        if (newRemainingEstimateModeStr != null && !newRemainingEstimateModeStr.isBlank()) {
            try {
                foundLog.setRemainingEstimateMode(
                        TimeLog.RemainingEstimateMode.valueOf(
                                newRemainingEstimateModeStr.trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) {
            }
        }

        if (request.getRemainingEstimateMinutes() != null) {
            foundLog.setCustomRemainingEstimateMinutes(request.getRemainingEstimateMinutes());
        }

        int diff = newTimeSpent - oldTimeSpent;
        int totalSpent = issue.getTimeLogs().stream()
                .mapToInt(TimeLog::getTimeSpentMinutes).sum();

        issue.setTimeSpentMinutes(totalSpent);

        if (request.getRemainingEstimateMinutes() != null
                && request.getRemainingEstimateMinutes() >= 0) {
            issue.setRemainingEstimateMinutes(request.getRemainingEstimateMinutes());
        } else if (newRemainingEstimateModeStr != null
                && "LEAVE".equalsIgnoreCase(newRemainingEstimateModeStr.trim())) {
            // Leave remaining estimate unchanged
        } else {
            int currentRemaining = issue.getRemainingEstimateMinutes();
            issue.setRemainingEstimateMinutes(Math.max(0, currentRemaining - diff));
        }

        issue.setUpdatedAt(Instant.now());

        if (timeLogAuditRepository != null) {
            String modifierName = null;

            if (userRepository != null && actorId != null && ObjectId.isValid(actorId)) {
                User modUser = userRepository.findById(new ObjectId(actorId)).orElse(null);

                if (modUser != null) {
                    modifierName = modUser.getName() != null && !modUser.getName().isBlank()
                            ? modUser.getName() : modUser.getEmail();
                }
            }

            if (modifierName == null || modifierName.isBlank()) {
                modifierName = request.getUserName() != null && !request.getUserName().isBlank()
                        ? request.getUserName()
                        : (foundLog.getUserName() != null ? foundLog.getUserName() : actorId);
            }

            String newModeStr = foundLog.getRemainingEstimateMode() != null
                    ? foundLog.getRemainingEstimateMode().name()
                    : request.getRemainingEstimateMode();

            TimeLogAudit audit = new TimeLogAudit(
                    foundLog.getId(), issue.getId(), "EDIT",
                    actorId, modifierName,
                    oldTimeSpent, oldDescription, oldWorkDate,
                    foundLog.getTimeSpentMinutes(), foundLog.getDescription(), foundLog.getWorkDate(),
                    oldRemainingEstimateMode, oldCustomRemainingEstimate,
                    newModeStr, foundLog.getCustomRemainingEstimateMinutes());

            timeLogAuditRepository.save(audit);
        }

        Issue saved = issueRepository.save(issue);

        if (broadcastService != null) broadcastService.broadcastIssueUpdated(saved);

        return saved;
    }

    @Transactional
    public Issue deleteTimeLog(String issueId, String timeLogId, String actorId) {
        if (timeLogId == null || timeLogId.isBlank()) {
            throw new IllegalArgumentException("Time log ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        TimeLog foundLog = null;

        for (TimeLog log : issue.getTimeLogs()) {
            if (timeLogId.equals(log.getId())) {
                foundLog = log;
                break;
            }
        }

        if (foundLog == null) {
            throw new IllegalArgumentException("Time log not found: " + timeLogId);
        }

        if (!isTimeLogModifierAuthorized(actorId, issue, project)) {
            throw new SecurityException(
                    "Forbidden: only the issue assignee or project manager can delete this work log");
        }

        if (timeLogAuditRepository != null) {
            String deleterName = null;

            if (userRepository != null && actorId != null && ObjectId.isValid(actorId)) {
                User delUser = userRepository.findById(new ObjectId(actorId)).orElse(null);

                if (delUser != null) {
                    deleterName = delUser.getName() != null && !delUser.getName().isBlank()
                            ? delUser.getName() : delUser.getEmail();
                }
            }

            if (deleterName == null || deleterName.isBlank()) {
                deleterName = foundLog.getUserName() != null
                        ? foundLog.getUserName() : actorId;
            }

            String prevMode = foundLog.getRemainingEstimateMode() != null
                    ? foundLog.getRemainingEstimateMode().name() : null;

            TimeLogAudit audit = new TimeLogAudit(
                    foundLog.getId(), issue.getId(), "DELETE",
                    actorId, deleterName,
                    foundLog.getTimeSpentMinutes(), foundLog.getDescription(),
                    foundLog.getWorkDate(),
                    null, null, null,
                    prevMode, foundLog.getCustomRemainingEstimateMinutes(),
                    null, null);

            timeLogAuditRepository.save(audit);
        }

        issue.getTimeLogs().remove(foundLog);

        int totalSpent = issue.getTimeLogs().stream()
                .mapToInt(TimeLog::getTimeSpentMinutes).sum();

        issue.setTimeSpentMinutes(totalSpent);
        issue.setRemainingEstimateMinutes(
                issue.getRemainingEstimateMinutes() + foundLog.getTimeSpentMinutes());
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);

        if (broadcastService != null) broadcastService.broadcastIssueUpdated(saved);

        return saved;
    }

    public Issue updateEstimate(
            String issueId, Integer originalEstimateMinutes,
            Integer remainingEstimateMinutes, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        User actor = null;

        if (userRepository != null && ObjectId.isValid(actorId)) {
            actor = userRepository.findById(new ObjectId(actorId)).orElse(null);
        }

        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());

        boolean isAssignee = issue.getAssigneeId() != null
                && (issue.getAssigneeId().equalsIgnoreCase(actorId)
                || (actor != null && actor.getEmail() != null
                && issue.getAssigneeId().equalsIgnoreCase(actor.getEmail().trim())));

        boolean isProjectOwner = project != null && project.getOwnerId() != null
                && (project.getOwnerId().equalsIgnoreCase(actorId)
                || (actor != null && actor.getEmail() != null
                && project.getOwnerId().equalsIgnoreCase(actor.getEmail().trim())));

        if (!isAssignee && !isProjectOwner && !isAdmin) {
            throw new SecurityException(
                    "Forbidden: only the issue assignee, project manager, or admin can update estimates");
        }

        if (originalEstimateMinutes != null) {
            if (originalEstimateMinutes < 0) {
                throw new IllegalArgumentException("Original estimate cannot be negative");
            }
            issue.setOriginalEstimateMinutes(originalEstimateMinutes);
        }

        if (remainingEstimateMinutes != null) {
            if (remainingEstimateMinutes < 0) {
                throw new IllegalArgumentException("Remaining estimate cannot be negative");
            }
            issue.setRemainingEstimateMinutes(remainingEstimateMinutes);
        } else if (originalEstimateMinutes != null && issue.getTimeSpentMinutes() == 0) {
            issue.setRemainingEstimateMinutes(originalEstimateMinutes);
        }

        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);
        if (broadcastService != null) broadcastService.broadcastIssueUpdated(saved);

        return saved;
    }

    // ATTACHMENTS

    public static class AttachmentDownloadResult {
        private final Attachment metadata;
        private final Resource resource;

        public AttachmentDownloadResult(Attachment metadata, Resource resource) {
            this.metadata = metadata;
            this.resource = resource;
        }

        public Attachment getMetadata() {
            return metadata;
        }

        public Resource getResource() {
            return resource;
        }
    }

    public Issue addAttachment(String issueId, MultipartFile file, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        if (!isAttachmentUploadAuthorized(actorId, issue, project)) {
            throw new SecurityException("Forbidden: only project members, project managers, admins, or the issue assignee can add attachments");
        }

        if (fileStorageService == null) {
            throw new IllegalStateException("File storage service unavailable");
        }

        String storedFilename = fileStorageService.saveAttachment(file);
        String uploaderName = null;

        if (userRepository != null && ObjectId.isValid(actorId)) {
            User actor = userRepository.findById(new ObjectId(actorId)).orElse(null);

            if (actor != null) {
                uploaderName = actor.getName() != null && !actor.getName().isBlank()
                        ? actor.getName() : actor.getEmail();
            }
        }

        if (uploaderName == null || uploaderName.isBlank()) uploaderName = actorId;

        String rawOriginal = file.getOriginalFilename();
        String cleanOriginal = "attachment";

        if (rawOriginal != null && !rawOriginal.isBlank()) {
            cleanOriginal = java.nio.file.Paths.get(rawOriginal).getFileName().toString();
        }

        Attachment attachment = new Attachment(
                UUID.randomUUID().toString(),
                cleanOriginal,
                storedFilename,
                file.getContentType() != null
                        ? file.getContentType() : "application/octet-stream",
                file.getSize(), actorId, uploaderName, Instant.now());

        issue.getAttachments().add(attachment);
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);
        if (broadcastService != null) broadcastService.broadcastIssueUpdated(saved);

        return saved;
    }

    public List<Attachment> getAttachments(String issueId, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        if (isProjectAttachmentManagerOrMember(actorId, issue, project)) {
            return issue.getAttachments();
        }

        if (isIssueAssignee(actorId, issue)) {
            return issue.getAttachments().stream()
                    .filter(attachment -> isAttachmentUploader(actorId, attachment))
                    .toList();
        }

        throw new SecurityException("Forbidden: insufficient permissions to view attachments");
    }

    public AttachmentDownloadResult getAttachmentResource(
            String issueId, String attachmentId, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        if (attachmentId == null || attachmentId.isBlank()) {
            throw new IllegalArgumentException("Attachment ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());

        Attachment found = null;

        for (Attachment attachment : issue.getAttachments()) {
            if (attachmentId.equals(attachment.getId())) {
                found = attachment;
                break;
            }
        }

        if (found == null) {
            throw new IllegalArgumentException("Attachment not found: " + attachmentId);
        }

        if (!canAccessAttachment(actorId, issue, project, found)) {
            throw new SecurityException("Forbidden: only project members can access all attachments; a non-member assignee can access only files they uploaded");
        }

        if (fileStorageService == null) {
            throw new IllegalStateException("File storage service unavailable");
        }

        Resource resource = fileStorageService.loadAttachment(found.getStoredFilename());
        return new AttachmentDownloadResult(found, resource);
    }

    public Issue deleteAttachment(String issueId, String attachmentId, String actorId) {
        if (actorId == null || actorId.isBlank()) {
            throw new SecurityException("Forbidden: actor ID is required");
        }

        if (attachmentId == null || attachmentId.isBlank()) {
            throw new IllegalArgumentException("Attachment ID is required");
        }

        Issue issue = getIssue(issueId);
        Project project = getProject(issue.getProjectId());
        Attachment found = null;

        for (Attachment attachment : issue.getAttachments()) {
            if (attachmentId.equals(attachment.getId())) {
                found = attachment;
                break;
            }
        }

        if (found == null) {
            throw new IllegalArgumentException("Attachment not found: " + attachmentId);
        }

        if (!isAttachmentEditAuthorized(actorId, issue, project)) {
            throw new SecurityException("Forbidden: only the issue assignee or project manager can delete attachments");
        }

        if (fileStorageService != null) {
            fileStorageService.deleteAttachment(found.getStoredFilename());
        }

        issue.getAttachments().remove(found);
        issue.setUpdatedAt(Instant.now());

        Issue saved = issueRepository.save(issue);
        if (broadcastService != null) broadcastService.broadcastIssueUpdated(saved);

        return saved;
    }
}
