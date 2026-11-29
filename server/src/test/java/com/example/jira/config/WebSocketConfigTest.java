package com.example.jira.config;

import com.example.jira.model.Project;
import com.example.jira.model.User;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.JwtService;
import com.example.jira.service.WebSocketBroadcastService;
import com.example.jira.service.WebSocketSubscriptionRegistry;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketConfigTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private Projectrepository projectRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WebSocketBroadcastService broadcastService;

    @Mock
    private WebSocketSubscriptionRegistry subscriptionRegistry;

    @Mock
    private MessageChannel messageChannel;

    private WebSocketConfig webSocketConfig;
    private ChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {
        webSocketConfig = new WebSocketConfig(
                jwtService, projectRepository, userRepository, "http://localhost:3000",
                broadcastService, subscriptionRegistry);
        interceptor = webSocketConfig.getChannelInterceptor();
        lenient().when(userRepository.findById(any(ObjectId.class))).thenAnswer(invocation -> {
            User user = new User();
            user.setId(invocation.getArgument(0));
            user.setRole("USER");
            return Optional.of(user);
        });
    }

    @Test
    void testConnect_ValidBearerToken_AuthenticatesSuccessfully() {
        String token = "valid-test-token";
        String userId = new ObjectId().toHexString();
        when(jwtService.validateToken(token)).thenReturn(true);
        when(jwtService.extractUserId(token)).thenReturn(userId);
        when(jwtService.extractClaims(token))
                .thenReturn(Map.of("exp", System.currentTimeMillis() / 1000 + 3600));
        lenient().when(jwtService.extractEmail(token)).thenReturn("outdated@example.com");
        lenient().when(jwtService.extractRole(token)).thenReturn("ADMIN");
        User persistedUser = new User();
        persistedUser.setId(new ObjectId(userId));
        persistedUser.setEmail("user@example.com");
        persistedUser.setRole("MEMBER");
        when(userRepository.findById(new ObjectId(userId))).thenReturn(Optional.of(persistedUser));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.addNativeHeader("Authorization", "Bearer " + token);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);

        StompHeaderAccessor resultAccessor = MessageHeaderAccessor.getAccessor(result, StompHeaderAccessor.class);
        assertNotNull(resultAccessor);
        assertNotNull(resultAccessor.getUser());
        assertEquals(userId, resultAccessor.getUser().getName());
        assertTrue(resultAccessor.getUser() instanceof StompPrincipal);
        StompPrincipal principal = (StompPrincipal) resultAccessor.getUser();
        assertEquals("MEMBER", principal.getRole());
        assertEquals("user@example.com", principal.getEmail());
    }

    @Test
    void testConnect_InvalidToken_ThrowsException() {
        String token = "invalid-token";
        when(jwtService.validateToken(token)).thenReturn(false);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", "Bearer " + token);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException ex = assertThrows(MessageDeliveryException.class, () ->
                interceptor.preSend(message, messageChannel));
        assertTrue(ex.getMessage().contains("Unauthorized: Invalid or missing JWT token"));
    }

    @Test
    void testConnect_MalformedSubject_ThrowsException() {
        String token = "malformed-subject-token";
        when(jwtService.validateToken(token)).thenReturn(true);
        when(jwtService.extractUserId(token)).thenReturn("not-an-object-id");

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", "Bearer " + token);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException exception = assertThrows(
                MessageDeliveryException.class, () -> interceptor.preSend(message, messageChannel));
        assertTrue(exception.getMessage().contains("Unauthorized: Invalid JWT subject"));
        verifyNoInteractions(userRepository);
    }

    @Test
    void testConnect_ExpiredJwt_RejectsEvenIfValidatorClaimsValid() {
        String token = "expired-token";
        String userId = new ObjectId().toHexString();
        when(jwtService.validateToken(token)).thenReturn(true);
        when(jwtService.extractUserId(token)).thenReturn(userId);
        when(jwtService.extractClaims(token))
                .thenReturn(Map.of("exp", System.currentTimeMillis() / 1000 - 1));
        User user = new User();
        user.setId(new ObjectId(userId));
        when(userRepository.findById(new ObjectId(userId))).thenReturn(Optional.of(user));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", "Bearer " + token);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException exception = assertThrows(
                MessageDeliveryException.class, () -> interceptor.preSend(message, messageChannel));
        assertTrue(exception.getMessage().contains("Invalid JWT expiration"));
    }

    @Test
    void testConnect_MissingToken_ThrowsException() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException ex = assertThrows(MessageDeliveryException.class, () ->
                interceptor.preSend(message, messageChannel));
        assertTrue(ex.getMessage().contains("Unauthorized: Invalid or missing JWT token"));
    }

    @Test
    void testConnect_DeletedOrInactiveUser_ThrowsException() {
        String deletedToken = "deleted-user-token";
        String deletedId = new ObjectId().toHexString();
        when(jwtService.validateToken(deletedToken)).thenReturn(true);
        when(jwtService.extractUserId(deletedToken)).thenReturn(deletedId);
        when(userRepository.findById(new ObjectId(deletedId))).thenReturn(Optional.empty());

        StompHeaderAccessor deletedAccessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        deletedAccessor.addNativeHeader("Authorization", "Bearer " + deletedToken);
        Message<?> deletedMessage = MessageBuilder.createMessage(new byte[0], deletedAccessor.getMessageHeaders());
        MessageDeliveryException deletedException = assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(deletedMessage, messageChannel));
        assertTrue(deletedException.getMessage().contains("Active user required"));

        String inactiveToken = "inactive-user-token";
        String inactiveId = new ObjectId().toHexString();
        when(jwtService.validateToken(inactiveToken)).thenReturn(true);
        when(jwtService.extractUserId(inactiveToken)).thenReturn(inactiveId);
        User inactiveUser = new User();
        inactiveUser.setId(new ObjectId(inactiveId));
        inactiveUser.setActive(false);
        when(userRepository.findById(new ObjectId(inactiveId))).thenReturn(Optional.of(inactiveUser));

        StompHeaderAccessor inactiveAccessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        inactiveAccessor.addNativeHeader("Authorization", "Bearer " + inactiveToken);
        Message<?> inactiveMessage = MessageBuilder.createMessage(new byte[0], inactiveAccessor.getMessageHeaders());
        MessageDeliveryException inactiveException = assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(inactiveMessage, messageChannel));
        assertTrue(inactiveException.getMessage().contains("Active user required"));
    }

    @Test
    void testSubscribe_UsesPersistedRoleInsteadOfStalePrincipalRole() {
        ObjectId projectId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setOwnerId(new ObjectId().toHexString());
        project.setMemberIds(List.of());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/project/" + projectId.toHexString() + "/issues");
        accessor.setUser(new StompPrincipal(new ObjectId().toHexString(), "ADMIN", "stale-admin@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException exception = assertThrows(
                MessageDeliveryException.class, () -> interceptor.preSend(message, messageChannel));
        assertTrue(exception.getMessage().contains("Forbidden: User does not have access to project"));
    }

    @Test
    void testSubscribe_ValidProjectOwner_SubscribesSuccessfully() {
        ObjectId projId = new ObjectId();
        Project project = new Project();
        project.setId(projId);
        String ownerId = new ObjectId().toHexString();
        project.setOwnerId(ownerId);
        project.setMemberIds(List.of(new ObjectId().toHexString()));

        when(projectRepository.findById(projId)).thenReturn(Optional.of(project));

        // Test subscribing to /issues
        StompHeaderAccessor accessorIssues = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessorIssues.setDestination("/topic/project/" + projId.toHexString() + "/issues");
        accessorIssues.setUser(new StompPrincipal(ownerId, "USER", "owner@example.com"));
        Message<?> messageIssues = MessageBuilder.createMessage(new byte[0], accessorIssues.getMessageHeaders());
        assertNotNull(interceptor.preSend(messageIssues, messageChannel));

        // Test subscribing to /sprints
        StompHeaderAccessor accessorSprints = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessorSprints.setDestination("/topic/project/" + projId.toHexString() + "/sprints");
        accessorSprints.setUser(new StompPrincipal(ownerId, "USER", "owner@example.com"));
        Message<?> messageSprints = MessageBuilder.createMessage(new byte[0], accessorSprints.getMessageHeaders());
        assertNotNull(interceptor.preSend(messageSprints, messageChannel));

        // Test subscribing to root project topic
        StompHeaderAccessor accessorRoot = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessorRoot.setDestination("/topic/project/" + projId.toHexString());
        accessorRoot.setUser(new StompPrincipal(ownerId, "USER", "owner@example.com"));
        Message<?> messageRoot = MessageBuilder.createMessage(new byte[0], accessorRoot.getMessageHeaders());
        assertNotNull(interceptor.preSend(messageRoot, messageChannel));
    }

    @Test
    void testSubscribe_TracksAuthorizedProjectSubscriptionsAndCleansThemUp() {
        ObjectId projectId = new ObjectId();
        ObjectId userId = new ObjectId();
        String sessionId = "active-session";
        Project project = new Project();
        project.setId(projectId);
        project.setOwnerId(userId.toHexString());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        StompHeaderAccessor subscribe = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subscribe.setSessionId(sessionId);
        subscribe.setSubscriptionId("issues-sub");
        subscribe.setDestination("/topic/project/" + projectId.toHexString() + "/issues");
        subscribe.setUser(new StompPrincipal(
                userId.toHexString(), "MEMBER", "member@example.com", Long.MAX_VALUE));
        Message<?> subscribeMessage = MessageBuilder.createMessage(new byte[0], subscribe.getMessageHeaders());

        assertNotNull(interceptor.preSend(subscribeMessage, messageChannel));
        verify(subscriptionRegistry).trackProjectSubscription(
                sessionId, "issues-sub", userId.toHexString(), Long.MAX_VALUE, projectId.toHexString(), false);

        StompHeaderAccessor unsubscribe = StompHeaderAccessor.create(StompCommand.UNSUBSCRIBE);
        unsubscribe.setSessionId(sessionId);
        unsubscribe.setSubscriptionId("issues-sub");
        Message<?> unsubscribeMessage = MessageBuilder.createMessage(new byte[0], unsubscribe.getMessageHeaders());
        assertNotNull(interceptor.preSend(unsubscribeMessage, messageChannel));
        verify(subscriptionRegistry).removeSubscription(sessionId, "issues-sub");

        StompHeaderAccessor disconnect = StompHeaderAccessor.create(StompCommand.DISCONNECT);
        disconnect.setSessionId(sessionId);
        Message<?> disconnectMessage = MessageBuilder.createMessage(new byte[0], disconnect.getMessageHeaders());
        assertNotNull(interceptor.preSend(disconnectMessage, messageChannel));
        verify(subscriptionRegistry).disconnect(sessionId);
    }

    @Test
    void testSubscribe_ValidProjectMember_SubscribesSuccessfully() {
        ObjectId projId = new ObjectId();
        Project project = new Project();
        project.setId(projId);
        project.setOwnerId(new ObjectId().toHexString());
        String memberId = new ObjectId().toHexString();
        String emailMemberId = new ObjectId().toHexString();
        project.setMemberIds(List.of(memberId, "colleague@example.com"));
        User emailMember = new User();
        emailMember.setId(new ObjectId(emailMemberId));
        emailMember.setEmail("colleague@example.com");
        emailMember.setRole("USER");
        when(userRepository.findById(new ObjectId(emailMemberId))).thenReturn(Optional.of(emailMember));

        when(projectRepository.findById(projId)).thenReturn(Optional.of(project));

        // Member match by user ID
        StompHeaderAccessor accessorById = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessorById.setDestination("/topic/project/" + projId.toHexString() + "/issues");
        accessorById.setUser(new StompPrincipal(memberId, "USER", "diff@example.com"));
        Message<?> messageById = MessageBuilder.createMessage(new byte[0], accessorById.getMessageHeaders());
        assertNotNull(interceptor.preSend(messageById, messageChannel));

        // Member match by user email
        StompHeaderAccessor accessorByEmail = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessorByEmail.setDestination("/topic/project/" + projId.toHexString() + "/issues");
        accessorByEmail.setUser(new StompPrincipal(emailMemberId, "USER", "old-email@example.com"));
        Message<?> messageByEmail = MessageBuilder.createMessage(new byte[0], accessorByEmail.getMessageHeaders());
        assertNotNull(interceptor.preSend(messageByEmail, messageChannel));
    }

    @Test
    void testSubscribe_AdministratorAccess_AllowedEvenIfNotMemberOrOwner() {
        ObjectId projId = new ObjectId();
        Project project = new Project();
        project.setId(projId);
        project.setOwnerId(new ObjectId().toHexString());
        project.setMemberIds(List.of(new ObjectId().toHexString()));
        String adminId = new ObjectId().toHexString();
        User admin = new User();
        admin.setId(new ObjectId(adminId));
        admin.setRole("ADMIN");
        when(userRepository.findById(new ObjectId(adminId))).thenReturn(Optional.of(admin));
        when(projectRepository.findById(projId)).thenReturn(Optional.of(project));

        StompHeaderAccessor accessorAdmin = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessorAdmin.setDestination("/topic/project/" + projId.toHexString() + "/issues");
        accessorAdmin.setUser(new StompPrincipal(adminId, "ADMIN", "admin@company.com"));
        Message<?> messageAdmin = MessageBuilder.createMessage(new byte[0], accessorAdmin.getMessageHeaders());

        Message<?> result = interceptor.preSend(messageAdmin, messageChannel);
        assertNotNull(result);
        verify(projectRepository).findById(projId);
    }

    @Test
    void testSubscribe_AdministratorCannotSubscribeToDeletedProject() {
        ObjectId projectId = new ObjectId();
        String adminId = new ObjectId().toHexString();
        User admin = new User();
        admin.setId(new ObjectId(adminId));
        admin.setRole("ADMIN");
        when(userRepository.findById(new ObjectId(adminId))).thenReturn(Optional.of(admin));
        when(projectRepository.findById(projectId)).thenReturn(Optional.empty());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/project/" + projectId.toHexString() + "/issues");
        accessor.setUser(new StompPrincipal(adminId, "ADMIN", "admin@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException exception = assertThrows(
                MessageDeliveryException.class, () -> interceptor.preSend(message, messageChannel));
        assertTrue(exception.getMessage().contains("Forbidden: User does not have access to project"));
    }

    @Test
    void testSubscribe_UnauthorizedUser_Rejected() {
        ObjectId projId = new ObjectId();
        Project project = new Project();
        project.setId(projId);
        project.setOwnerId(new ObjectId().toHexString());
        project.setMemberIds(List.of(new ObjectId().toHexString()));

        when(projectRepository.findById(projId)).thenReturn(Optional.of(project));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/project/" + projId.toHexString() + "/issues");
        accessor.setUser(new StompPrincipal(new ObjectId().toHexString(), "USER", "stranger@other.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException ex = assertThrows(MessageDeliveryException.class, () ->
                interceptor.preSend(message, messageChannel));
        assertTrue(ex.getMessage().contains("Forbidden: User does not have access to project"));
    }

    @Test
    void testSubscribe_InvalidProjectId_Rejected() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/project/invalid-project-id/issues");
        String userId = new ObjectId().toHexString();
        accessor.setUser(new StompPrincipal(userId, "USER", "user@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException ex = assertThrows(MessageDeliveryException.class, () ->
                interceptor.preSend(message, messageChannel));
        assertTrue(ex.getMessage().contains("Forbidden: User does not have access to project"));
    }

    @Test
    void testSubscribe_NonExistentProjectId_Rejected() {
        ObjectId nonExistentId = new ObjectId();
        when(projectRepository.findById(nonExistentId)).thenReturn(Optional.empty());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/project/" + nonExistentId.toHexString() + "/issues");
        accessor.setUser(new StompPrincipal(new ObjectId().toHexString(), "USER", "user@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException ex = assertThrows(MessageDeliveryException.class, () ->
                interceptor.preSend(message, messageChannel));
        assertTrue(ex.getMessage().contains("Forbidden: User does not have access to project"));
    }

    @Test
    void testSubscribe_UnauthenticatedUser_Rejected() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/project/6af4a7244cd81c3c43442b91/issues");
        // No user set
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException ex = assertThrows(MessageDeliveryException.class, () ->
                interceptor.preSend(message, messageChannel));
        assertTrue(ex.getMessage().contains("Unauthorized: User not authenticated"));
    }

    @Test
    void testSubscribe_UserNotification_Self_Allowed() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setLeaveMutable(true);
        String userId = new ObjectId().toHexString();
        accessor.setDestination("/topic/user/" + userId + "/notifications");
        accessor.setUser(new StompPrincipal(userId, "USER", "user@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);
    }

    @Test
    void testSubscribe_UserNotification_OtherUser_Rejected() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/user/" + new ObjectId().toHexString() + "/notifications");
        accessor.setUser(new StompPrincipal(new ObjectId().toHexString(), "USER", "user@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException ex = assertThrows(MessageDeliveryException.class, () ->
                interceptor.preSend(message, messageChannel));
        assertTrue(ex.getMessage().contains("Forbidden: User not authorized to subscribe to notifications"));
    }

    @Test
    void testSubscribe_UserNotification_Admin_Allowed() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setLeaveMutable(true);
        String adminId = new ObjectId().toHexString();
        User admin = new User();
        admin.setId(new ObjectId(adminId));
        admin.setRole("ADMIN");
        when(userRepository.findById(new ObjectId(adminId))).thenReturn(Optional.of(admin));
        accessor.setDestination("/topic/user/" + new ObjectId().toHexString() + "/notifications");
        accessor.setUser(new StompPrincipal(adminId, "ADMIN", "admin@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);
    }

    @Test
    void outboundProjectEvent_RevalidatesAndAllowsCurrentProjectMember() {
        ObjectId projectId = new ObjectId();
        ObjectId userId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of(userId.toHexString()));
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        Message<?> message = outboundProjectMessage(projectId, userId, "session-1");

        assertNotNull(webSocketConfig.getOutboundChannelInterceptor().preSend(message, messageChannel));
        verify(projectRepository).findById(projectId);
        verifyNoInteractions(broadcastService);
    }

    @Test
    void outboundProjectEvent_DropsFrameAndNotifiesExistingSessionAfterMembershipRemoval() {
        ObjectId projectId = new ObjectId();
        ObjectId userId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        Message<?> message = outboundProjectMessage(projectId, userId, "session-removed");

        assertNull(webSocketConfig.getOutboundChannelInterceptor().preSend(message, messageChannel));
        verify(broadcastService).sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void outboundProjectEvent_UsesCurrentRoleRatherThanEstablishedPrincipalRole() {
        ObjectId projectId = new ObjectId();
        ObjectId userId = new ObjectId();
        User currentUser = new User();
        currentUser.setId(userId);
        currentUser.setRole("MEMBER");
        when(userRepository.findById(userId)).thenReturn(Optional.of(currentUser));
        Project project = new Project();
        project.setId(projectId);
        project.setOwnerId(new ObjectId().toHexString());
        project.setMemberIds(List.of());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        Message<?> message = outboundProjectMessage(projectId, userId, "session-role-downgrade", "ADMIN");

        assertNull(webSocketConfig.getOutboundChannelInterceptor().preSend(message, messageChannel));
        verify(broadcastService).sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void outboundProjectEvent_DropsFramesForInactiveOrDeletedUser() {
        ObjectId projectId = new ObjectId();
        ObjectId userId = new ObjectId();
        User inactive = new User();
        inactive.setId(userId);
        inactive.setActive(false);
        lenient().when(userRepository.findById(userId)).thenReturn(Optional.of(inactive));

        Message<?> message = outboundProjectMessage(projectId, userId, "session-inactive");
        assertNull(webSocketConfig.getOutboundChannelInterceptor().preSend(message, messageChannel));

        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        Message<?> deletedUserMessage = outboundProjectMessage(projectId, userId, "session-deleted");
        assertNull(webSocketConfig.getOutboundChannelInterceptor().preSend(deletedUserMessage, messageChannel));
        verify(projectRepository, never()).findById(projectId);
    }

    @Test
    void outboundProjectEvent_RevokesAllActiveSessionsForSameRemovedUser() {
        ObjectId projectId = new ObjectId();
        ObjectId userId = new ObjectId();
        Project project = new Project();
        project.setId(projectId);
        project.setMemberIds(List.of());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        var outboundInterceptor = webSocketConfig.getOutboundChannelInterceptor();
        assertNull(outboundInterceptor.preSend(
                outboundProjectMessage(projectId, userId, "session-tab-1"), messageChannel));
        assertNull(outboundInterceptor.preSend(
                outboundProjectMessage(projectId, userId, "session-tab-2"), messageChannel));

        verify(broadcastService, times(2))
                .sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void outboundProjectEvent_DropsFrameAfterEstablishedSessionTokenExpires() {
        ObjectId projectId = new ObjectId();
        ObjectId userId = new ObjectId();
        Message<?> expiredSessionMessage = outboundProjectMessage(
                projectId, userId, "session-expired", "MEMBER", System.currentTimeMillis() - 1);

        assertNull(webSocketConfig.getOutboundChannelInterceptor()
                .preSend(expiredSessionMessage, messageChannel));
        verify(projectRepository, never()).findById(projectId);
        verify(broadcastService).sendProjectAccessRevoked(userId.toHexString(), projectId.toHexString());
    }

    @Test
    void outboundAccessRevocationControlIsDeliveredOnlyToItsOwnPrincipal() {
        ObjectId userId = new ObjectId();

        SimpMessageHeaderAccessor ownAccessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        ownAccessor.setLeaveMutable(true);
        ownAccessor.setDestination("/topic/user/" + userId.toHexString() + "/access");
        ownAccessor.setUser(new StompPrincipal(userId.toHexString(), "MEMBER", "user@example.com"));
        Message<?> ownMessage = MessageBuilder.createMessage(new byte[0], ownAccessor.getMessageHeaders());
        assertNotNull(webSocketConfig.getOutboundChannelInterceptor().preSend(ownMessage, messageChannel));

        ownAccessor.setUser(new StompPrincipal(new ObjectId().toHexString(), "ADMIN", "other@example.com"));
        Message<?> otherMessage = MessageBuilder.createMessage(new byte[0], ownAccessor.getMessageHeaders());
        assertNull(webSocketConfig.getOutboundChannelInterceptor().preSend(otherMessage, messageChannel));
    }

    @Test
    void clientCannotPublishToBrokerTopics() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setDestination("/topic/project/" + new ObjectId().toHexString() + "/issues");
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        MessageDeliveryException exception = assertThrows(MessageDeliveryException.class,
                () -> interceptor.preSend(message, messageChannel));
        assertTrue(exception.getMessage().contains("Client message publishing is not enabled"));
    }

    @Test
    void authenticatedSessionMaySendOnlyPresenceHeartbeatDestination() {
        ObjectId userId = new ObjectId();
        ObjectId projectId = new ObjectId();

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setDestination("/app/project/" + projectId.toHexString() + "/presence/heartbeat");
        accessor.setSessionId("presence-session");
        accessor.setUser(new StompPrincipal(userId.toHexString(), "ADMIN", "stale@example.com"));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertNotNull(interceptor.preSend(message, messageChannel));
        verifyNoInteractions(userRepository, projectRepository, subscriptionRegistry);
    }

    private Message<?> outboundProjectMessage(ObjectId projectId, ObjectId userId, String sessionId) {
        return outboundProjectMessage(projectId, userId, sessionId, "MEMBER", Long.MAX_VALUE);
    }

    private Message<?> outboundProjectMessage(
            ObjectId projectId, ObjectId userId, String sessionId, String principalRole) {
        return outboundProjectMessage(projectId, userId, sessionId, principalRole, Long.MAX_VALUE);
    }

    private Message<?> outboundProjectMessage(
            ObjectId projectId, ObjectId userId, String sessionId, String principalRole, long expiresAtMillis) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        accessor.setLeaveMutable(true);
        accessor.setDestination("/topic/project/" + projectId.toHexString() + "/issues");
        accessor.setSessionId(sessionId);
        accessor.setUser(new StompPrincipal(
                userId.toHexString(), principalRole, "stale@example.com", expiresAtMillis));
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
