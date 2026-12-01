package com.example.jira.controller;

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
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectControllerTest {

    @Mock
    private Projectrepository projectRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WebSocketBroadcastService broadcastService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private WebSocketSubscriptionRegistry subscriptionRegistry;

    private Projectcontroller projectController;

    private ObjectId projectId;
    private Project project;
    private String ownerId;

    @BeforeEach
    void setUp() {
        projectController = new Projectcontroller(
                projectRepository,
                userRepository,
                broadcastService,
                notificationService,
                passwordEncoder,
                jwtService,
                subscriptionRegistry
        );

        projectId = new ObjectId();
        ownerId = new ObjectId().toHexString();
        project = new Project();
        project.setId(projectId);
        project.setName("Test Project");
        project.setOwnerId(ownerId);
        project.setMemberIds(new ArrayList<>());
        User owner = new User();
        owner.setId(new ObjectId(ownerId));
        owner.setRole("MEMBER");
        lenient().when(userRepository.findById(new ObjectId(ownerId))).thenReturn(Optional.of(owner));
    }

    private String ownerAuthHeader() {
        when(jwtService.validateToken("owner-token")).thenReturn(true);
        when(jwtService.extractUserId("owner-token")).thenReturn(ownerId);
        return "Bearer owner-token";
    }

    @Test
    void getAllProjectsReturnsOnlyProjectsOwnedByOrSharedWithAuthenticatedUser() {
        Project memberProject = new Project();
        memberProject.setOwnerId(new ObjectId().toHexString());
        memberProject.setMemberIds(List.of(ownerId));
        Project unrelatedProject = new Project();
        unrelatedProject.setOwnerId(new ObjectId().toHexString());

        when(projectRepository.findAll())
                .thenReturn(List.of(project, memberProject, unrelatedProject));

        List<Project> projects = projectController.getAllProjects(ownerAuthHeader());

        assertEquals(List.of(project, memberProject), projects);
    }

    @Test
    void getAllProjectsRejectsMissingAuthentication() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectController.getAllProjects(null));

        assertEquals(401, exception.getStatusCode().value());
        verify(projectRepository, never()).findAll();
    }

    @Test
    void testAddMember_ExistingUser_SuccessfullyAdded() {
        ObjectId existingUserId = new ObjectId();
        User existingUser = new User();
        existingUser.setId(existingUserId);
        existingUser.setEmail("testuser.jira2026@gmail.com");
        existingUser.setName("Test User");

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findByEmail("testuser.jira2026@gmail.com")).thenReturn(Optional.of(existingUser));
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findByIdIn(anyList())).thenReturn(List.of(existingUser));

        AddMemberRequest request = new AddMemberRequest("testuser.jira2026@gmail.com", "Test User", "Engineering", "MEMBER");

        ProjectResponse response = projectController.addMember(
                projectId.toHexString(), request, ownerAuthHeader());

        assertNotNull(response);
        assertTrue(response.getMemberIds().contains(existingUserId.toHexString()));
        verify(projectRepository).save(project);
        verify(broadcastService).broadcastProjectUpdated(project);
        verify(notificationService).notify(
                eq(existingUserId.toHexString()),
                eq(ownerId),
                eq("PROJECT_MEMBER_ADDED"),
                contains("Test Project"),
                isNull(),
                eq(projectId.toHexString())
        );
    }

    @Test
    void testAddMember_NewUser_AutoProvisionsAndAdds() {
        ObjectId newUserId = new ObjectId();
        User savedNewUser = new User();
        savedNewUser.setId(newUserId);
        savedNewUser.setEmail("newuser@example.com");
        savedNewUser.setName("New User");

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findByEmail("newuser@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hashed-pwd");
        when(userRepository.save(any(User.class))).thenReturn(savedNewUser);
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findByIdIn(anyList())).thenReturn(List.of(savedNewUser));

        AddMemberRequest request = new AddMemberRequest("newuser@example.com", "New User", "Design", "MEMBER");

        ProjectResponse response = projectController.addMember(
                projectId.toHexString(), request, ownerAuthHeader());

        assertNotNull(response);
        assertTrue(response.getMemberIds().contains(newUserId.toHexString()));
        verify(userRepository).save(any(User.class));
        verify(projectRepository).save(project);
    }

    @Test
    void testAddMember_AlreadyMember_ThrowsConflict() {
        ObjectId existingUserId = new ObjectId();
        User existingUser = new User();
        existingUser.setId(existingUserId);
        existingUser.setEmail("testuser.jira2026@gmail.com");

        project.setMemberIds(List.of(existingUserId.toHexString()));

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findByEmail("testuser.jira2026@gmail.com")).thenReturn(Optional.of(existingUser));

        AddMemberRequest request = new AddMemberRequest("testuser.jira2026@gmail.com", null, null, null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                projectController.addMember(projectId.toHexString(), request, ownerAuthHeader()));

        assertEquals(409, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("already a member"));
    }

    @Test
    void testAddMember_InvalidEmailFormat_ThrowsBadRequest() {
        AddMemberRequest request = new AddMemberRequest("notanemail", "Name", "Engineering", "MEMBER");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                projectController.addMember(projectId.toHexString(), request, null));

        assertEquals(400, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("Invalid email format"));
    }

    @Test
    void testAddMember_RejectsMissingAuthentication() {
        AddMemberRequest request = new AddMemberRequest(
                "newuser@example.com", "New User", "Engineering", "ADMIN");
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                projectController.addMember(projectId.toHexString(), request, null));

        assertEquals(401, ex.getStatusCode().value());
        verify(userRepository, never()).save(any(User.class));
        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void testAddMember_OrdinaryMemberCannotGrantAdminRole() {
        ObjectId memberObjectId = new ObjectId();
        String memberId = memberObjectId.toHexString();
        project.setMemberIds(List.of(memberId));
        User member = new User();
        member.setId(memberObjectId);
        member.setRole("MEMBER");

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(jwtService.validateToken("member-token")).thenReturn(true);
        when(jwtService.extractUserId("member-token")).thenReturn(memberId);
        when(userRepository.findById(memberObjectId)).thenReturn(Optional.of(member));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                projectController.addMember(
                        projectId.toHexString(),
                        new AddMemberRequest("newadmin@example.com", "New Admin", "Dev", "ADMIN"),
                        "Bearer member-token"));

        assertEquals(403, ex.getStatusCode().value());
        verify(userRepository, never()).findByEmail(anyString());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void testAddMember_CannotProvisionAdminUsingCallerSelectedRole() {
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findByEmail("newadmin@example.com")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                projectController.addMember(
                        projectId.toHexString(),
                        new AddMemberRequest("newadmin@example.com", "New Admin", "Dev", "ADMIN"),
                        ownerAuthHeader()));

        assertEquals(403, ex.getStatusCode().value());
        verify(userRepository, never()).save(any(User.class));
        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void testUpdateProject_OrdinaryMemberCannotChangeMembership() {
        ObjectId memberObjectId = new ObjectId();
        String memberId = memberObjectId.toHexString();
        project.setMemberIds(List.of(memberId));
        User member = new User();
        member.setId(memberObjectId);
        member.setRole("MEMBER");

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(jwtService.validateToken("member-token")).thenReturn(true);
        when(jwtService.extractUserId("member-token")).thenReturn(memberId);
        when(userRepository.findById(memberObjectId)).thenReturn(Optional.of(member));

        Project updated = new Project();
        updated.setMemberIds(List.of(new ObjectId().toHexString()));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                projectController.updateProject(
                        projectId.toHexString(), updated, "Bearer member-token"));

        assertEquals(403, ex.getStatusCode().value());
        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void testRemoveMember_Success() {
        String memberId = new ObjectId().toHexString();
        project.setMemberIds(new ArrayList<>(List.of(memberId)));

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProjectResponse response = projectController.removeMember(
                projectId.toHexString(), memberId, ownerAuthHeader());

        assertNotNull(response);
        assertFalse(response.getMemberIds().contains(memberId));
        verify(projectRepository).save(project);
        verify(broadcastService).broadcastProjectUpdated(project);
        verify(subscriptionRegistry).revokeProjectAccess(memberId, projectId.toHexString());
    }

    @Test
    void testRemoveMember_NotMember_ThrowsNotFound() {
        project.setMemberIds(new ArrayList<>());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                projectController.removeMember(
                        projectId.toHexString(), "non-existent-user", ownerAuthHeader()));

        assertEquals(404, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("not a member"));
    }

    @Test
    void testDeleteProject_RequiresProjectManager() {
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> projectController.deleteProject(projectId.toHexString(), null));

        assertEquals(401, exception.getStatusCode().value());
        verify(projectRepository, never()).deleteById(any(ObjectId.class));
    }

    @Test
    void testDeleteProject_OwnerCanDelete() {
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        projectController.deleteProject(projectId.toHexString(), ownerAuthHeader());

        verify(projectRepository).deleteById(projectId);
        verify(subscriptionRegistry).revokeProject(projectId.toHexString());
    }

    @Test
    void testUpdateProject_NotifiesRemovedMembersAfterSaving() {
        String memberId = new ObjectId().toHexString();
        project.setMemberIds(new ArrayList<>(List.of(memberId)));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Project updated = new Project();
        updated.setMemberIds(List.of());
        projectController.updateProject(projectId.toHexString(), updated, ownerAuthHeader());

        verify(projectRepository).save(project);
        verify(subscriptionRegistry).revokeProjectAccess(memberId, projectId.toHexString());
    }

    @Test
    void testRemoveMember_InvalidatesSubscriptionOnlyAfterCommit() {
        String memberId = new ObjectId().toHexString();
        project.setMemberIds(new ArrayList<>(List.of(memberId)));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TransactionSynchronizationManager.initSynchronization();

        try {
            projectController.removeMember(projectId.toHexString(), memberId, ownerAuthHeader());

            verify(subscriptionRegistry, never()).revokeProjectAccess(anyString(), anyString());
            for (TransactionSynchronization synchronization
                    : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }
            verify(subscriptionRegistry).revokeProjectAccess(memberId, projectId.toHexString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void testRemoveMember_RollbackDoesNotInvalidateSubscription() {
        String memberId = new ObjectId().toHexString();
        project.setMemberIds(new ArrayList<>(List.of(memberId)));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
        TransactionSynchronizationManager.initSynchronization();

        try {
            projectController.removeMember(projectId.toHexString(), memberId, ownerAuthHeader());
            TransactionSynchronizationManager.clearSynchronization();

            verify(subscriptionRegistry, never()).revokeProjectAccess(anyString(), anyString());
        } finally {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }
    }

    @Test
    void testCreateProject_DoesNotReuseClientSuppliedId() {
        Project requested = new Project();
        requested.setId(new ObjectId());
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Project created = projectController.createProject(requested, ownerAuthHeader());

        assertNull(created.getId());
        assertEquals(ownerId, created.getOwnerId());
    }
}
