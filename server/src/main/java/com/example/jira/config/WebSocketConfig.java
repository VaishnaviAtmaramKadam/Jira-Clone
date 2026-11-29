package com.example.jira.config;

import java.security.Principal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import com.example.jira.model.Project;
import com.example.jira.model.User;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.JwtService;
import com.example.jira.service.WebSocketBroadcastService;
import com.example.jira.service.WebSocketSubscriptionRegistry;

@Configuration
@EnableWebSocketMessageBroker
@EnableScheduling
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketConfig.class);

    private final JwtService jwtService;
    private final Projectrepository projectRepository;
    private final UserRepository userRepository;
    private final WebSocketBroadcastService broadcastService;
    private final WebSocketSubscriptionRegistry subscriptionRegistry;
    private final String[] allowedOrigins;

    public WebSocketConfig(JwtService jwtService, Projectrepository projectRepository, UserRepository userRepository) {
        this(jwtService, projectRepository, userRepository, "http://localhost:3000", null);
    }

    private boolean isPrincipalExpired(Principal principal) {
        return principal instanceof StompPrincipal stompPrincipal && stompPrincipal.isExpired(System.currentTimeMillis());
    }

    public WebSocketConfig(JwtService jwtService, Projectrepository projectRepository, UserRepository userRepository,
                           @Value("${app.websocket.allowed-origins:http://localhost:3000}") String allowedOrigins) {
        this(jwtService, projectRepository, userRepository, allowedOrigins, null);
    }

    public WebSocketConfig(JwtService jwtService, Projectrepository projectRepository, UserRepository userRepository,
                           @Value("${app.websocket.allowed-origins:http://localhost:3000}") String allowedOrigins,
                           @Lazy WebSocketBroadcastService broadcastService) {
        this(jwtService, projectRepository, userRepository, allowedOrigins, broadcastService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public WebSocketConfig(JwtService jwtService, Projectrepository projectRepository, UserRepository userRepository,
                           @Value("${app.websocket.allowed-origins:http://localhost:3000}") String allowedOrigins,
                           @Lazy WebSocketBroadcastService broadcastService,
                           @Lazy WebSocketSubscriptionRegistry subscriptionRegistry) {
        this.jwtService = jwtService;
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.broadcastService = broadcastService;
        this.subscriptionRegistry = subscriptionRegistry;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(origin -> !origin.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic");
        config.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins);
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins).withSockJS();
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(getChannelInterceptor());
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(getOutboundChannelInterceptor());
    }

    public ChannelInterceptor getChannelInterceptor() {
        return new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor != null) {
                    if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                        authenticateStompConnection(accessor);
                    } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                        authorizeStompSubscription(accessor);
                    } else if (StompCommand.UNSUBSCRIBE.equals(accessor.getCommand())) {
                        if (subscriptionRegistry != null) {
                            subscriptionRegistry.removeSubscription(accessor.getSessionId(), accessor.getSubscriptionId());
                        }
                    } else if (StompCommand.DISCONNECT.equals(accessor.getCommand())) {
                        if (subscriptionRegistry != null) {
                            subscriptionRegistry.disconnect(accessor.getSessionId());
                        }
                    } else if (StompCommand.SEND.equals(accessor.getCommand())) {
                        authorizePresenceHeartbeat(accessor);
                    }
                }
                return message;
            }
        };
    }

    public ChannelInterceptor getOutboundChannelInterceptor() {
        return new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.wrap(message);
                if (accessor.getMessageType() != SimpMessageType.MESSAGE) {
                    return message;
                }
                String destination = accessor.getDestination();
                if (destination == null) {
                    return message;
                }
                Principal principal = accessor.getUser();
                if (principal == null) {
                    return message;
                }
                if (isPrincipalExpired(principal)) {
                    revokeAccessIfPossible(accessor, principal);
                    return null;
                }
                if (destination.startsWith("/topic/project/")) {
                    String[] parts = destination.split("/");
                    if (parts.length < 4) {
                        return null;
                    }
                    String projectIdStr = parts[3];
                    String userIdStr = principal.getName();
                    ObjectId projectId;
                    ObjectId userId;
                    try {
                        projectId = new ObjectId(projectIdStr);
                        userId = new ObjectId(userIdStr);
                    } catch (Exception e) {
                        return null;
                    }
                    Optional<User> optUser = userRepository.findById(userId);
                    if (optUser.isEmpty() || !optUser.get().isActive()) {
                        revokeAccessIfPossible(accessor, principal);
                        return null;
                    }
                    User user = optUser.get();
                    if (!user.getRole().equalsIgnoreCase(principal.getName()) &&
                            !(principal instanceof StompPrincipal sp && user.getRole().equalsIgnoreCase(sp.getRole()))) {
                        revokeAccessIfPossible(accessor, principal);
                        return null;
                    }
                    Optional<Project> optProj = projectRepository.findById(projectId);
                    if (optProj.isEmpty()) {
                        revokeAccessIfPossible(accessor, principal);
                        return null;
                    }
                    Project project = optProj.get();
                    boolean isMember = project.getMemberIds().contains(userIdStr) ||
                            (project.getOwnerId() != null && project.getOwnerId().equalsIgnoreCase(userIdStr));
                    if (!isMember) {
                        revokeAccessIfPossible(accessor, principal);
                        return null;
                    }
                    return message;
                }
                if (destination.startsWith("/topic/user/")) {
                    return message;
                }
                return message;
            }

            private void revokeAccessIfPossible(SimpMessageHeaderAccessor accessor, Principal principal) {
                if (broadcastService != null && principal instanceof StompPrincipal sp) {
                    try {
                        String dest = accessor.getDestination();
                        String[] parts = dest != null ? dest.split("/") : new String[0];
                        String projId = (parts.length > 3) ? parts[3] : null;
                        String userId = sp.getName();
                        if (projId != null && userId != null) {
                            broadcastService.sendProjectAccessRevoked(userId, projId);
                        }
                    } catch (Exception ignored) {}
                }
            }
        };
    }

    private void authenticateStompConnection(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader == null || authHeader.isBlank()) {
            authHeader = accessor.getFirstNativeHeader("authorization");
        }
        if (authHeader == null || authHeader.isBlank()) {
            authHeader = accessor.getFirstNativeHeader("token");
        }
        String token = null;
        if (authHeader != null && !authHeader.isBlank()) {
            if (authHeader.startsWith("Bearer ") || authHeader.startsWith("bearer ")) {
                token = authHeader.substring(7).trim();
            } else {
                token = authHeader.trim();
            }
        }
        if (token == null || !jwtService.validateToken(token)) {
            logger.warn("WebSocket CONNECT rejected: Invalid or missing JWT token");
            throw new MessageDeliveryException("Unauthorized: Invalid or missing JWT token");
        }
        String userId = jwtService.extractUserId(token);
        if (userId == null || !ObjectId.isValid(userId)) {
            throw new MessageDeliveryException("Unauthorized: Invalid JWT subject");
        }
        User user = userRepository.findById(new ObjectId(userId)).orElse(null);
        if (user == null || !user.isActive()) {
            throw new MessageDeliveryException("Unauthorized: Active user required");
        }
        Map<String, Object> claims = jwtService.extractClaims(token);
        Object expirationClaim = claims != null ? claims.get("exp") : null;
        if (!(expirationClaim instanceof Number expiration) ||
                expiration.longValue() <= 0 ||
                expiration.longValue() > Long.MAX_VALUE / 1000 ||
                expiration.longValue() * 1000 <= System.currentTimeMillis()) {
            throw new MessageDeliveryException("Unauthorized: Invalid JWT expiration");
        }
        accessor.setUser(new StompPrincipal(user.getId(), user.getRole(), user.getEmail(), expiration.longValue() * 1000));
        logger.info("WebSocket CONNECT authenticated for user: {}", user.getId());
    }

    private void authorizeStompSubscription(StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal == null) {
            logger.warn("WebSocket SUBSCRIBE rejected: User not authenticated");
            throw new MessageDeliveryException("Unauthorized: User not authenticated");
        }
        if (isPrincipalExpired(principal)) {
            throw new MessageDeliveryException("Unauthorized: JWT expired");
        }
        String destination = accessor.getDestination();
        if (destination == null || destination.isBlank()) {
            return;
        }
        if (destination.startsWith("/topic/project/")) {
            String subPath = destination.substring("/topic/project/".length());
            int slashIndex = subPath.indexOf('/');
            String projectId = slashIndex != -1 ? subPath.substring(0, slashIndex) : subPath;
            User user = getActivePrincipalUser(principal);
            if (user == null || !isUserAuthorizedForProject(user, projectId)) {
                logger.warn("WebSocket SUBSCRIBE forbidden: User {} not authorized for project {}", principal.getName(), projectId);
                throw new MessageDeliveryException("Forbidden: User does not have access to project " + projectId);
            }
            if (subscriptionRegistry != null && accessor.getSessionId() != null && accessor.getSubscriptionId() != null) {
                boolean presenceSubscription = destination.equals("/topic/project/" + projectId + "/presence");
                subscriptionRegistry.trackProjectSubscription(
                        accessor.getSessionId(),
                        accessor.getSubscriptionId(),
                        user.getId(),
                        principal instanceof StompPrincipal sp ? sp.getExpiresAtMillis() : Long.MAX_VALUE,
                        projectId,
                        presenceSubscription);
            }
        }
        if (destination.startsWith("/topic/user/")) {
            String subPath = destination.substring("/topic/user/".length());
            int slashIndex = subPath.indexOf('/');
            String targetUserId = slashIndex != -1 ? subPath.substring(0, slashIndex) : subPath;
            User user = getActivePrincipalUser(principal);
            boolean isAdmin = user != null && "ADMIN".equalsIgnoreCase(user.getRole());
            boolean isSelf = user != null && user.getId().equalsIgnoreCase(targetUserId);
            if (!isAdmin && !isSelf) {
                logger.warn("WebSocket SUBSCRIBE forbidden: User {} not authorized for user notifications {}",
                        principal.getName(), targetUserId);
                throw new MessageDeliveryException("Forbidden: User not authorized to subscribe to notifications for " + targetUserId);
            }
        }
    }

    private void authorizePresenceHeartbeat(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (destination == null || !destination.matches("^/app/project/[a-fA-F0-9]{24}/presence/heartbeat$")) {
            throw new MessageDeliveryException("Forbidden: Client message publishing is not enabled");
        }
        Principal principal = accessor.getUser();
        if (principal == null || isPrincipalExpired(principal) || subscriptionRegistry == null) {
            throw new MessageDeliveryException("Unauthorized presence heartbeat");
        }
    }

    private User getActivePrincipalUser(Principal principal) {
        if (principal == null || principal.getName() == null) {
            return null;
        }
        String userId = principal.getName();
        if (!ObjectId.isValid(userId)) {
            return null;
        }
        User user = userRepository.findById(new ObjectId(userId)).orElse(null);
        return user != null && user.isActive() ? user : null;
    }

    private String projectIdFromDestination(String destination) {
        String remainder = destination.substring("/topic/project/".length());
        int slashIndex = remainder.indexOf('/');
        String projectId = slashIndex >= 0 ? remainder.substring(0, slashIndex) : remainder;
        return ObjectId.isValid(projectId) ? projectId : null;
    }

    private boolean isUserAuthorizedForProject(User user, String projectId) {
        if (projectId == null || projectId.isBlank() || !ObjectId.isValid(projectId)) {
            return false;
        }
        Optional<Project> projectOpt = projectRepository.findById(new ObjectId(projectId));
        if (projectOpt.isEmpty()) {
            return false;
        }
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            return true;
        }
        Project project = projectOpt.get();
        String normUserId = user.getId();
        String normEmail = user.getEmail() != null ? user.getEmail().trim() : "";
        if (project.getOwnerId() != null && !project.getOwnerId().isBlank()) {
            String ownerId = project.getOwnerId().trim();
            if (!normUserId.isEmpty() && ownerId.equalsIgnoreCase(normUserId)) {
                return true;
            }
            if (!normEmail.isEmpty() && ownerId.equalsIgnoreCase(normEmail)) {
                return true;
            }
        }
        List<String> memberIds = project.getMemberIds();
        if (memberIds != null && !memberIds.isEmpty()) {
            for (String member : memberIds) {
                if (member != null && !member.isBlank()) {
                    String m = member.trim();
                    if (!normUserId.isEmpty() && m.equalsIgnoreCase(normUserId)) {
                        return true;
                    }
                    if (!normEmail.isEmpty() && m.equalsIgnoreCase(normEmail)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
