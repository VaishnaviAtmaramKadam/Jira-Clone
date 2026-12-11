package com.example.jira.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.bson.types.ObjectId;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.example.jira.dto.AddMemberRequest;
import com.example.jira.dto.ProjectResponse;
import com.example.jira.model.Project;
import com.example.jira.model.User;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.JwtService;
import com.example.jira.service.NotificationService;
import com.example.jira.service.WebSocketBroadcastService;
import com.example.jira.service.WebSocketSubscriptionRegistry;
import com.example.jira.service.WebSocketOutboxService;

@CrossOrigin(origins = "*")
@RestController
@RequestMapping("/api/projects")
public class Projectcontroller {

    private final Projectrepository projectrepository;
    private final UserRepository userRepository;
    private final WebSocketBroadcastService broadcastService;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final WebSocketSubscriptionRegistry subscriptionRegistry;
    private final WebSocketOutboxService outboxService;

    public Projectcontroller(
            Projectrepository projectrepository,
            UserRepository userRepository) {
        this(projectrepository, userRepository, null, null, null, null);
    }

    public Projectcontroller(
            Projectrepository projectrepository,
            UserRepository userRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService) {
        this(projectrepository, userRepository, broadcastService, null, null, null);
    }

    public Projectcontroller(
            Projectrepository projectrepository,
            UserRepository userRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable NotificationService notificationService,
            @org.springframework.lang.Nullable PasswordEncoder passwordEncoder,
            @org.springframework.lang.Nullable JwtService jwtService) {
        this(projectrepository, userRepository, broadcastService, notificationService,
                passwordEncoder, jwtService, null);
    }

    public Projectcontroller(
            Projectrepository projectrepository,
            UserRepository userRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable NotificationService notificationService,
            @org.springframework.lang.Nullable PasswordEncoder passwordEncoder,
            @org.springframework.lang.Nullable JwtService jwtService,
            @org.springframework.lang.Nullable WebSocketSubscriptionRegistry subscriptionRegistry) {
        this(projectrepository, userRepository, broadcastService, notificationService, passwordEncoder,
                jwtService, subscriptionRegistry, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public Projectcontroller(
            Projectrepository projectrepository,
            UserRepository userRepository,
            @org.springframework.lang.Nullable WebSocketBroadcastService broadcastService,
            @org.springframework.lang.Nullable NotificationService notificationService,
            @org.springframework.lang.Nullable PasswordEncoder passwordEncoder,
            @org.springframework.lang.Nullable JwtService jwtService,
            @org.springframework.lang.Nullable WebSocketSubscriptionRegistry subscriptionRegistry,
            @org.springframework.lang.Nullable WebSocketOutboxService outboxService) {

        this.projectrepository = projectrepository;
        this.userRepository = userRepository;
        this.broadcastService = broadcastService;
        this.notificationService = notificationService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.subscriptionRegistry = subscriptionRegistry;
        this.outboxService = outboxService;
    }

    private String extractActorId(String authHeader) {
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = authHeader.substring(7).trim();
            if (jwtService != null && jwtService.validateToken(token)) {
                String actorId = jwtService.extractUserId(token);
                if (actorId != null && ObjectId.isValid(actorId)) {
                    User actor = userRepository.findById(new ObjectId(actorId)).orElse(null);
                    if (actor != null && actor.isActive()) {
                        return actorId;
                    }
                }
            }
        }
        return null;
    }

    private void requireMembershipManager(Project project, String authHeader) {
        String actorId = extractActorId(authHeader);
        if (actorId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }

        User actor = userRepository.findById(new ObjectId(actorId)).orElse(null);
        if (actor != null && matchesProjectIdentity(project.getOwnerId(), actor)) {
            return;
        }

        boolean isMember = actor != null && project.getMemberIds() != null
                && project.getMemberIds().stream()
                .anyMatch(memberId -> matchesProjectIdentity(memberId, actor));
        if (isMember && ("ADMIN".equalsIgnoreCase(actor.getRole())
                || matchesProjectIdentity(project.getProjectManagerId(), actor))) {
            return;
        }

        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Project manager permission required");
    }

    private boolean matchesProjectIdentity(String projectIdentity, User user) {
        if (projectIdentity == null || user == null) {
            return false;
        }
        return projectIdentity.equalsIgnoreCase(user.getId())
                || (user.getEmail() != null && projectIdentity.equalsIgnoreCase(user.getEmail().trim()));
    }

    private void revokeProjectAccessAfterCommit(Collection<String> identities, String projectId) {
        if ((broadcastService == null && subscriptionRegistry == null)
                || identities == null || projectId == null) {
            return;
        }

        Set<String> recipientIds = new HashSet<>();
        for (String identity : identities) {
            if (identity == null || identity.isBlank()) {
                continue;
            }
            String userId = ObjectId.isValid(identity)
                    ? identity
                    : userRepository.findByEmail(identity.trim())
                            .map(User::getId)
                            .orElse(null);
            if (userId != null) {
                User user = userRepository.findById(new ObjectId(userId)).orElse(null);
                Project project = ObjectId.isValid(projectId)
                        ? projectrepository.findById(new ObjectId(projectId)).orElse(null)
                        : null;
                boolean retainsAccess = user != null && user.isActive() && project != null
                        && ("ADMIN".equalsIgnoreCase(user.getRole())
                        || matchesProjectIdentity(project.getOwnerId(), user)
                        || (project.getMemberIds() != null && project.getMemberIds().stream()
                        .anyMatch(memberId -> matchesProjectIdentity(memberId, user))));
                if (!retainsAccess) {
                    recipientIds.add(userId);
                }
            }
        }
        for (String userId : recipientIds) {
            afterCommit(() -> {
                if (subscriptionRegistry != null) {
                    subscriptionRegistry.revokeProjectAccess(userId, projectId);
                } else if (broadcastService != null) {
                    broadcastService.sendProjectAccessRevoked(userId, projectId);
                }
            });
        }
    }

    private ProjectResponse buildProjectResponse(Project project) {
        // FETCH OWNER
        User owner = null;
        String ownerId = project.getOwnerId();
        if (ownerId != null && ObjectId.isValid(ownerId)) {
            owner = userRepository.findById(new ObjectId(ownerId)).orElse(null);
        }

        // FETCH MEMBER IDS
        List<String> memberIds = project.getMemberIds() != null
                ? project.getMemberIds()
                : Collections.emptyList();

        // CONVERT STRING IDS TO OBJECT IDS
        List<ObjectId> memberObjectIds = memberIds.stream()
                .filter(memberId -> memberId != null && ObjectId.isValid(memberId))
                .map(ObjectId::new)
                .toList();

        // FETCH TEAM MEMBERS
        List<User> members = memberObjectIds.isEmpty()
                ? Collections.emptyList()
                : userRepository.findByIdIn(memberObjectIds);

        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                owner,
                project.getProjectManagerId() != null ? project.getProjectManagerId() : project.getOwnerId(),
                resolveProjectManagerName(project),
                memberIds,
                members
        );
    }

    private String resolveProjectManagerName(Project project) {
        String managerId = project.getProjectManagerId() != null
                ? project.getProjectManagerId() : project.getOwnerId();
        if (managerId == null) return null;
        User manager = ObjectId.isValid(managerId)
                ? userRepository.findById(new ObjectId(managerId)).orElse(null)
                : userRepository.findByEmail(managerId).orElse(null);
        return manager != null ? manager.getName() : null;
    }

    // CREATE PROJECT
    @PostMapping
    @Transactional
    public Project createProject(
            @RequestBody Project project,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = extractActorId(authHeader);
        if (actorId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }
        project.setId(null);
        project.setOwnerId(actorId);
        project.setProjectManagerId(actorId);

        if (project.getMemberIds() == null) {
            project.setMemberIds(Collections.emptyList());
        }

        return projectrepository.save(project);
    }

    // GET ACCESSIBLE PROJECTS
    @GetMapping
    public List<Project> getAllProjects(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String actorId = extractActorId(authHeader);
        if (actorId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Valid token required");
        }

        User actor = userRepository.findById(new ObjectId(actorId)).orElse(null);
        if (actor == null || !actor.isActive()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Active user required");
        }

        return projectrepository.findAll().stream()
                .filter(project -> matchesProjectIdentity(project.getOwnerId(), actor)
                        || (project.getMemberIds() != null && project.getMemberIds().stream()
                        .anyMatch(memberId -> matchesProjectIdentity(memberId, actor))))
                .peek(project -> project.setProjectManagerName(resolveProjectManagerName(project)))
                .toList();
    }

    // GET PROJECT DETAILS
    @GetMapping("/{id}")
    public ProjectResponse getProjectById(
            @PathVariable String id) {

        if (!ObjectId.isValid(id)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid project ID"
            );
        }

        Project project = projectrepository
                .findById(new ObjectId(id))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project not found"
                ));

        return buildProjectResponse(project);
    }

    // ADD MEMBER TO PROJECT
    @PostMapping("/{id}/members")
    @Transactional
    public ProjectResponse addMember(
            @PathVariable String id,
            @RequestBody AddMemberRequest request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        if (!ObjectId.isValid(id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid project ID");
        }

        if (request == null || request.getEmail() == null || request.getEmail().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member email is required");
        }

        String email = request.getEmail().trim().toLowerCase();
        if (!email.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid email format");
        }

        Project project = projectrepository.findById(new ObjectId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        requireMembershipManager(project, authHeader);

        // Find or create user
        Optional<User> existingUserOpt = userRepository.findByEmail(email);
        User memberUser;

        if (existingUserOpt.isPresent()) {
            memberUser = existingUserOpt.get();
        } else {
            if ("ADMIN".equalsIgnoreCase(request.getRole())) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "A new project administrator must be provisioned by a trusted administrator"
                );
            }

            // Auto-provision user account for this email
            User newUser = new User();
            newUser.setEmail(email);
            String displayName = request.getName() != null && !request.getName().isBlank()
                    ? request.getName().trim()
                    : email.split("@")[0];
            newUser.setName(displayName);
            newUser.setRole("MEMBER");
            newUser.setGroup(request.getGroup() != null && !request.getGroup().isBlank() ? request.getGroup() : "Engineering");
            newUser.setAvatar("https://i.pravatar.cc/150?u=" + email);

            String defaultPassword = email.split("@")[0] + "@123";
            newUser.setPassword(passwordEncoder != null ? passwordEncoder.encode(defaultPassword) : defaultPassword);
            memberUser = userRepository.save(newUser);
        }

        List<String> memberIds = project.getMemberIds() != null
                ? new ArrayList<>(project.getMemberIds())
                : new ArrayList<>();

        String memberId = memberUser.getId();

        // Check if user is already the project owner
        if (project.getOwnerId() != null && project.getOwnerId().equalsIgnoreCase(memberId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User is already the owner of this project");
        }

        // Check if already a member
        if (memberIds.contains(memberId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User is already a member of this project");
        }

        // Apply the selected project-team group to an existing account.
        // Keep the user's name, email, password, and role unchanged.
        if (existingUserOpt.isPresent()
                && request.getGroup() != null
                && !request.getGroup().isBlank()) {
            memberUser.setGroup(request.getGroup().trim());
            userRepository.save(memberUser);
        }

        memberIds.add(memberId);
        project.setMemberIds(memberIds);

        Project saved = projectrepository.save(project);
        if (broadcastService != null) {
            recordProjectUpdated(saved);
        }

        // Send notification to the newly added member
        if (notificationService != null) {
            String actorId = extractActorId(authHeader);
            notificationService.notify(
                    memberId,
                    actorId,
                    "PROJECT_MEMBER_ADDED",
                    "You were added to team for project: " + project.getName(),
                    null,
                    project.getId()
            );
        }

        return buildProjectResponse(saved);
    }

    // REMOVE MEMBER FROM PROJECT
    @DeleteMapping("/{id}/members/{userId}")
    @Transactional
    public ProjectResponse removeMember(
            @PathVariable String id,
            @PathVariable String userId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        if (!ObjectId.isValid(id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid project ID");
        }
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User ID is required");
        }

        Project project = projectrepository.findById(new ObjectId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        requireMembershipManager(project, authHeader);

        List<String> memberIds = project.getMemberIds() != null
                ? new ArrayList<>(project.getMemberIds())
                : new ArrayList<>();
        String removedMemberIdentity = memberIds.stream()
                .filter(member -> member.equalsIgnoreCase(userId))
                .findFirst()
                .orElse(userId);

        if (!memberIds.contains(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User is not a member of this project");
        }

        memberIds.remove(userId);
        project.setMemberIds(memberIds);

        // If the current manager is removed, return management to the project owner.
        if (project.getProjectManagerId() != null
                && project.getProjectManagerId().equalsIgnoreCase(userId)) {
            project.setProjectManagerId(project.getOwnerId());
        }

        Project saved = projectrepository.save(project);
        if (broadcastService != null) {
            recordProjectUpdated(saved);
        }
        revokeProjectAccessAfterCommit(List.of(removedMemberIdentity), saved.getId());

        return buildProjectResponse(saved);
    }

    // ASSIGN PROJECT MANAGER
    @PutMapping("/{id}/manager")
    @Transactional
    public ProjectResponse updateProjectManager(
            @PathVariable String id,
            @RequestBody Map<String, String> request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (!ObjectId.isValid(id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid project ID");
        }
        Project project = projectrepository.findById(new ObjectId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        requireMembershipManager(project, authHeader);

        String managerId = request != null ? request.get("projectManagerId") : null;
        if (managerId == null || managerId.isBlank() || !ObjectId.isValid(managerId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valid project manager is required");
        }
        User manager = userRepository.findById(new ObjectId(managerId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project manager not found"));
        boolean isOwner = matchesProjectIdentity(project.getOwnerId(), manager);
        boolean isMember = project.getMemberIds() != null && project.getMemberIds().stream()
                .anyMatch(memberId -> matchesProjectIdentity(memberId, manager));
        if (!manager.isActive() || (!isOwner && !isMember)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project manager must be an active project member");
        }

        project.setProjectManagerId(manager.getId());
        Project saved = projectrepository.save(project);
        return buildProjectResponse(saved);
    }

    // UPDATE PROJECT
    @PutMapping("/{id}")
    @Transactional
    public Project updateProject(
            @PathVariable String id,
            @RequestBody Project updated,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        if (!ObjectId.isValid(id)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid project ID"
            );
        }

        Project project = projectrepository
                .findById(new ObjectId(id))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project not found"
                ));

        requireMembershipManager(project, authHeader);

        List<String> oldMemberIds = project.getMemberIds() != null
                ? new ArrayList<>(project.getMemberIds())
                : Collections.emptyList();
        if (updated.getName() != null) {
            project.setName(updated.getName());
        }

        if (updated.getDescription() != null) {
            project.setDescription(updated.getDescription());
        }

        if (updated.getMemberIds() != null) {
            project.setMemberIds(updated.getMemberIds());
        }

        if (updated.getKey() != null) {
            project.setKey(updated.getKey());
        }

        Project saved = projectrepository.save(project);
        if (broadcastService != null) {
            recordProjectUpdated(saved);
        }
        Set<String> retainedMemberIds = new HashSet<>();
        if (saved.getMemberIds() != null) {
            saved.getMemberIds().stream()
                    .filter(member -> member != null)
                    .map(member -> member.trim().toLowerCase())
                    .forEach(retainedMemberIds::add);
        }
        List<String> removedMemberIds = oldMemberIds.stream()
                .filter(member -> member != null
                        && !retainedMemberIds.contains(member.trim().toLowerCase()))
                .toList();
        revokeProjectAccessAfterCommit(removedMemberIds, saved.getId());
        return saved;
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

    private void recordProjectUpdated(Project project) {
        if (outboxService != null) {
            outboxService.recordProjectEvent("PROJECT_UPDATED", project.getId(), project);
        } else {
            afterCommit(() -> broadcastService.broadcastProjectUpdated(project));
        }
    }

    // DELETE PROJECT
    @DeleteMapping("/{id}")
    @Transactional
    public void deleteProject(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        if (!ObjectId.isValid(id)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid project ID"
            );
        }

        ObjectId objectId = new ObjectId(id);

        Project project = projectrepository.findById(objectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));
        requireMembershipManager(project, authHeader);
        projectrepository.deleteById(objectId);
        List<String> recipients = new ArrayList<>();
        if (project.getOwnerId() != null) {
            recipients.add(project.getOwnerId());
        }
        if (project.getMemberIds() != null) {
            recipients.addAll(project.getMemberIds());
        }
        if (subscriptionRegistry != null) {
            afterCommit(() -> subscriptionRegistry.revokeProject(project.getId()));
        } else {
            revokeProjectAccessAfterCommit(recipients, project.getId());
        }
    }
}
