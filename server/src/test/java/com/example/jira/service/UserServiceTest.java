package com.example.jira.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.dto.ChangePasswordRequest;
import com.example.jira.dto.LoginRequest;
import com.example.jira.dto.SignupRequest;
import com.example.jira.dto.UpdateProfileRequest;
import com.example.jira.model.User;
import com.example.jira.repository.UserRepository;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private EmailService emailService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private UserService userService;

    private ObjectId userId;
    private User testUser;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretKey", "test-secret-key-12345678901234567890123456789012");
        ReflectionTestUtils.setField(jwtService, "expirationMs", 3600000L);

        userService = new UserService(userRepository, passwordEncoder, jwtService, fileStorageService, emailService);

        userId = new ObjectId();
        testUser = new User();
        testUser.setId(userId);
        testUser.setName("Alice Doe");
        testUser.setEmail("alice@example.com");
        testUser.setPassword(passwordEncoder.encode("secret123"));
        testUser.setRole("USER");
        testUser.setCreatedAt(Instant.now());
    }

    @Test
    void testSignup_Success_HashesPasswordAndGeneratesJwtToken() {
        SignupRequest request = new SignupRequest(
                "Bob Smith", "bob@example.com", "password123", "USER", null, "Dev"
        );

        when(userRepository.findByEmail("bob@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(new ObjectId());
            return u;
        });

        User created = userService.signup(request);

        assertNotNull(created);
        assertEquals("Bob Smith", created.getName());
        assertEquals("bob@example.com", created.getEmail());
        assertTrue(passwordEncoder.matches("password123", created.getPassword()));
        assertNotNull(created.getToken());
        assertTrue(jwtService.validateToken(created.getToken()));
        assertEquals(created.getId(), jwtService.extractUserId(created.getToken()));
    }

    @Test
    void testSignup_CannotChooseAdminRole() {
        SignupRequest request = new SignupRequest(
                "New Admin", "newadmin@example.com", "password123", "ADMIN", null, "Dev"
        );

        when(userRepository.findByEmail("newadmin@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(new ObjectId());
            return user;
        });

        User created = userService.signup(request);

        assertEquals("USER", created.getRole());
        assertEquals("USER", jwtService.extractRole(created.getToken()));
    }

    @Test
    void testSignup_DuplicateEmail_Throws() {
        SignupRequest request = new SignupRequest(
                "Alice", "alice@example.com", "password123", "USER", null, null
        );

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(testUser));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.signup(request));
        assertEquals("Email already exists", ex.getMessage());
    }

    @Test
    void testSignup_InvalidEmail_Throws() {
        SignupRequest request = new SignupRequest(
                "Alice", "invalid-email", "password123", "USER", null, null
        );

        assertThrows(IllegalArgumentException.class, () -> userService.signup(request));
    }

    @Test
    void testSignup_ShortPassword_Throws() {
        SignupRequest request = new SignupRequest(
                "Alice", "alice@example.com", "123", "USER", null, null
        );

        assertThrows(IllegalArgumentException.class, () -> userService.signup(request));
    }

    @Test
    void testLogin_Success_ReturnsUserWithToken() {
        LoginRequest request = new LoginRequest("alice@example.com", "secret123");

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(testUser));

        User loggedIn = userService.login(request);

        assertNotNull(loggedIn);
        assertNotNull(loggedIn.getToken());
        assertTrue(jwtService.validateToken(loggedIn.getToken()));
        assertEquals(userId.toHexString(), jwtService.extractUserId(loggedIn.getToken()));
    }

    @Test
    void testLogin_WrongPassword_Throws() {
        LoginRequest request = new LoginRequest("alice@example.com", "wrongpassword");

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(testUser));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.login(request));
        assertEquals("Invalid credentials", ex.getMessage());
    }

    @Test
    void testLogin_UserNotFound_Throws() {
        LoginRequest request = new LoginRequest("unknown@example.com", "secret123");

        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> userService.login(request));
    }

    @Test
    void testLogin_InactiveUserCannotAuthenticate() {
        testUser.setActive(false);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(testUser));

        assertThrows(IllegalArgumentException.class,
                () -> userService.login(new LoginRequest("alice@example.com", "secret123")));
    }

    @Test
    void testChangePassword_Success_HashesNewPassword() {
        ChangePasswordRequest request = new ChangePasswordRequest("secret123", "NewSecret456!", "NewSecret456!");

        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String token = jwtService.generateToken(testUser);
        User updated = userService.changePassword(userId.toHexString(), request, token);

        assertNotNull(updated);
        assertTrue(passwordEncoder.matches("NewSecret456!", updated.getPassword()));
        assertFalse(passwordEncoder.matches("secret123", updated.getPassword()));
    }

    @Test
    void testChangePassword_WrongCurrentPassword_Throws() {
        ChangePasswordRequest request = new ChangePasswordRequest("wrongOldPassword", "newSecret456", "newSecret456");

        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(userId.toHexString(), request, jwtService.generateToken(testUser)));
        assertEquals("Current password is incorrect", ex.getMessage());
    }

    @Test
    void testChangePassword_SameAsOld_Throws() {
        ChangePasswordRequest request = new ChangePasswordRequest("secret123", "secret123", "secret123");

        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(userId.toHexString(), request, jwtService.generateToken(testUser)));
        assertEquals("New password cannot be the same as the current password", ex.getMessage());
    }

    @Test
    void testChangePassword_ConfirmPasswordMismatch_Throws() {
        ChangePasswordRequest request = new ChangePasswordRequest("secret123", "newSecret456", "mismatch789");

        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(userId.toHexString(), request, jwtService.generateToken(testUser)));
        assertEquals("New password and confirm password do not match", ex.getMessage());
    }

    @Test
    void testChangePassword_UnauthorizedToken_Throws() {
        User otherUser = new User();
        otherUser.setId(new ObjectId());
        otherUser.setEmail("other@example.com");
        otherUser.setRole("USER");
        String otherUserToken = jwtService.generateToken(otherUser);

        ChangePasswordRequest request = new ChangePasswordRequest("secret123", "newSecret456", "newSecret456");
        when(userRepository.findById(otherUser.getObjectId())).thenReturn(Optional.of(otherUser));

        assertThrows(SecurityException.class,
                () -> userService.changePassword(userId.toHexString(), request, otherUserToken));
    }

    @Test
    void testUpdateProfile_Success() {
        UpdateProfileRequest request = new UpdateProfileRequest(
                "Alice Johnson", "alice.new@example.com", "https://avatar.com/new.png", "QA Team"
        );

        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        when(userRepository.findByEmail("alice.new@example.com")).thenReturn(Optional.empty());
        when(emailService.sendEmail(anyString(), anyString(), anyString())).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String token = jwtService.generateToken(testUser);
        User updated = userService.updateProfile(userId.toHexString(), request, token);

        assertEquals("Alice Johnson", updated.getName());
        assertEquals("alice@example.com", updated.getEmail());
        assertEquals("alice.new@example.com", updated.getPendingEmail());
        assertNotNull(updated.getEmailVerificationToken());
        assertEquals("https://avatar.com/new.png", updated.getAvatar());
        assertEquals("QA Team", updated.getGroup());
        assertNull(updated.getToken());
    }

    @Test
    void testUpdateProfile_DuplicateEmail_Throws() {
        User existingUser = new User();
        existingUser.setId(new ObjectId());
        existingUser.setEmail("taken@example.com");

        UpdateProfileRequest request = new UpdateProfileRequest("Alice", "taken@example.com", null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        when(userRepository.findByEmail("taken@example.com")).thenReturn(Optional.of(existingUser));

        assertThrows(IllegalArgumentException.class,
                () -> userService.updateProfile(userId.toHexString(), request, jwtService.generateToken(testUser)));
    }

    @Test
    void updateProfileRejectsMissingAndInvalidTokens() {
        assertThrows(ResponseStatusException.class,
                () -> userService.updateProfile(userId.toHexString(), new UpdateProfileRequest(), null));
        assertThrows(ResponseStatusException.class,
                () -> userService.updateProfile(userId.toHexString(), new UpdateProfileRequest(), "not-a-jwt"));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateProfileRejectsForgedAdminRoleClaim() {
        String[] parts = jwtService.generateToken(testUser).split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        assertTrue(payload.contains("\"role\":\"USER\""));
        String forgedPayload = payload.replace("\"role\":\"USER\"", "\"role\":\"ADMIN\"");
        String forgedToken = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(forgedPayload.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        assertThrows(ResponseStatusException.class, () -> userService.updateProfile(
                userId.toHexString(),
                new UpdateProfileRequest("Forged Admin", null, null, null),
                forgedToken));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void authenticateRejectsExpiredTokenAndMalformedSubject() {
        ReflectionTestUtils.setField(jwtService, "expirationMs", -1000L);
        String expiredToken = jwtService.generateToken(testUser);
        assertThrows(ResponseStatusException.class, () -> userService.authenticate(expiredToken));

        ReflectionTestUtils.setField(jwtService, "expirationMs", 3600000L);
        User malformedSubject = new User();
        String malformedToken = jwtService.generateToken(malformedSubject);
        assertThrows(ResponseStatusException.class, () -> userService.authenticate(malformedToken));
    }

    @Test
    void authenticateRejectsDeletedAndInactiveUsers() {
        String token = jwtService.generateToken(testUser);
        when(userRepository.findById(userId)).thenReturn(Optional.empty(), Optional.of(testUser));
        assertThrows(ResponseStatusException.class, () -> userService.authenticate(token));

        testUser.setActive(false);
        assertThrows(ResponseStatusException.class, () -> userService.authenticate(token));
    }

    @Test
    void updateProfileRejectsDifferentUserEvenWithAdminClaim() {
        User admin = new User();
        admin.setId(new ObjectId());
        admin.setRole("ADMIN");
        when(userRepository.findById(admin.getObjectId())).thenReturn(Optional.of(admin));

        assertThrows(SecurityException.class, () -> userService.updateProfile(
                userId.toHexString(),
                new UpdateProfileRequest("Changed Name", null, null, null),
                jwtService.generateToken(admin)));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void profileUpdateCannotChangeRoleAndRejectsUnsafeAvatarUrl() {
        testUser.setRole("USER");
        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        User updated = userService.updateProfile(
                userId.toHexString(),
                new UpdateProfileRequest("Alice Doe", null, null, "Quality"),
                jwtService.generateToken(testUser));
        assertEquals("USER", updated.getRole());

        assertThrows(IllegalArgumentException.class, () -> userService.updateProfile(
                userId.toHexString(),
                new UpdateProfileRequest(null, null, "javascript:alert(1)", null),
                jwtService.generateToken(testUser)));
    }

    @Test
    void changePasswordRejectsMissingTokenAndRequiresConfirmation() {
        ChangePasswordRequest request = new ChangePasswordRequest("secret123", "newSecret456", "newSecret456");
        assertThrows(ResponseStatusException.class,
                () -> userService.changePassword(userId.toHexString(), request, null));
        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        assertThrows(IllegalArgumentException.class, () -> userService.changePassword(
                userId.toHexString(),
                new ChangePasswordRequest("secret123", "newSecret456", null),
                jwtService.generateToken(testUser)));
    }

    @Test
    void testJwtService_GenerateAndValidate() {
        String token = jwtService.generateToken(testUser);
        assertNotNull(token);
        assertTrue(jwtService.validateToken(token));
        assertEquals(userId.toHexString(), jwtService.extractUserId(token));
        assertEquals("alice@example.com", jwtService.extractEmail(token));
        assertEquals("USER", jwtService.extractRole(token));
    }

    @Test
    void testJwtService_TamperedToken_FailsValidation() {
        String token = jwtService.generateToken(testUser);
        String tampered = token.substring(0, token.length() - 5) + "abcde";
        assertFalse(jwtService.validateToken(tampered));
    }

    @Test
    void testUploadAvatar_Success() {
        MultipartFile file = mock(MultipartFile.class);
        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        when(fileStorageService.saveAvatar(userId.toHexString(), file)).thenReturn("/api/uploads/avatars/avatar-alice.png");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String token = jwtService.generateToken(testUser);
        User updated = userService.uploadAvatar(userId.toHexString(), file, token);

        assertEquals("/api/uploads/avatars/avatar-alice.png", updated.getAvatar());
        verify(fileStorageService).saveAvatar(userId.toHexString(), file);
    }

    @Test
    void testUploadAvatar_Unauthorized_Throws() {
        User otherUser = new User();
        otherUser.setId(new ObjectId());
        otherUser.setEmail("other@example.com");
        otherUser.setRole("USER");
        String otherUserToken = jwtService.generateToken(otherUser);

        MultipartFile file = mock(MultipartFile.class);
        when(userRepository.findById(otherUser.getObjectId())).thenReturn(Optional.of(otherUser));

        assertThrows(SecurityException.class,
                () -> userService.uploadAvatar(userId.toHexString(), file, otherUserToken));
    }

    @Test
    void uploadAvatarRejectsMissingAndTamperedTokensBeforeSaving() {
        MultipartFile file = mock(MultipartFile.class);
        String token = jwtService.generateToken(testUser);
        String tamperedToken = token.substring(0, token.length() - 2) + "ab";

        assertThrows(ResponseStatusException.class,
                () -> userService.uploadAvatar(userId.toHexString(), file, null));
        assertThrows(ResponseStatusException.class,
                () -> userService.uploadAvatar(userId.toHexString(), file, tamperedToken));
        verify(fileStorageService, never()).saveAvatar(any(), any());
    }

    @Test
    void byIdProfileRequiresAuthenticationAndReturnsUserForAssigneeDisplay() {
        assertThrows(ResponseStatusException.class, () -> userService.getUserProfile(userId.toHexString(), null));
        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));

        User profile = userService.getUserProfile(
                userId.toHexString(), jwtService.generateToken(testUser));
        assertEquals(userId.toHexString(), profile.getId());
        assertEquals("alice@example.com", profile.getEmail());
    }
}
