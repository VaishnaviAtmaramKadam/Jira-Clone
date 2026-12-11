package com.example.jira.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Base64;
import java.util.Objects;
import java.util.regex.Pattern;

import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.jira.dto.ChangePasswordRequest;
import com.example.jira.dto.LoginRequest;
import com.example.jira.dto.SignupRequest;
import com.example.jira.dto.UpdateProfileRequest;
import com.example.jira.model.User;
import com.example.jira.repository.UserRepository;

@Service
public class UserService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final FileStorageService fileStorageService;
    private final EmailService emailService;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl = "http://localhost:3000";


    private final SecureRandom secureRandom = new SecureRandom();

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            FileStorageService fileStorageService) {
        this(userRepository, passwordEncoder, jwtService, fileStorageService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            FileStorageService fileStorageService,
            @org.springframework.lang.Nullable EmailService emailService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.fileStorageService = fileStorageService;
        this.emailService = emailService;
    }

    // =========================
    // SIGNUP
    // =========================
    public User signup(SignupRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Signup request is required");
        }

        String name = request.getName() != null ? request.getName().trim() : "";
        if (name.length() < 2) {
            throw new IllegalArgumentException("Name must be at least 2 characters");
        }

        String email = request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        if (email.isBlank() || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("A valid email address is required");
        }

        if (userRepository.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("Email already exists");
        }

        String password = request.getPassword();
        if (password == null || password.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters");
        }

        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole("USER");
        user.setAvatar(request.getAvatar() != null && !request.getAvatar().isBlank()
                ? request.getAvatar()
                : "https://i.pravatar.cc/150?u=" + email);
        user.setGroup(request.getGroup());
        user.setCreatedAt(Instant.now());

        User savedUser = userRepository.save(user);
        savedUser.setToken(jwtService.generateToken(savedUser));
        return savedUser;
    }

    // =========================
    // LOGIN
    // =========================
    public User login(LoginRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Login request is required");
        }

        String email = request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        String password = request.getPassword();

        if (email.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("Email and password are required");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        if (!user.isActive() || !passwordEncoder.matches(password, user.getPassword())) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        user.setToken(jwtService.generateToken(user));
        return user;
    }

    // =========================
    // GET USER BY ID
    // =========================
    public User getUserById(String id) {
        ObjectId objectId = parseObjectId(id);
        return userRepository.findById(objectId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    public User authenticate(String token) {
        if (!jwtService.validateToken(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid bearer token is required");
        }

        String subject = jwtService.extractUserId(token);
        if (subject == null || !ObjectId.isValid(subject)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authentication subject");
        }

        User actor = userRepository.findById(new ObjectId(subject))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable"));
        if (!actor.isActive()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable");
        }
        return actor;
    }

    public User getUserProfile(String id, String token) {
        authenticate(token);
        User user = getUserById(id);
        if (!user.isActive()) {
            throw new IllegalArgumentException("User not found");
        }
        return user;
    }

    // =========================
    // UPDATE PROFILE
    // =========================
    public User updateProfile(String id, UpdateProfileRequest request, String token) {
        User actor = authenticate(token);
        requireSelf(actor, id);
        ObjectId objectId = parseObjectId(id);
        User user = userRepository.findById(objectId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (request == null) {
            throw new IllegalArgumentException("Profile update request is required");
        }
        if (request.getName() != null) {
            String name = request.getName().trim();
            if (name.length() < 2 || name.length() > 100 || hasControlCharacters(name)) {
                throw new IllegalArgumentException("Name must be between 2 and 100 characters");
            }
            user.setName(name);
        }

        if (request.getEmail() != null) {
            String newEmail = request.getEmail().trim().toLowerCase();
            if (!newEmail.equalsIgnoreCase(user.getEmail())) {
                if (newEmail.isBlank() || !EMAIL_PATTERN.matcher(newEmail).matches()) {
                    throw new IllegalArgumentException("A valid email address is required");
                }
                if (newEmail.length() > 254) {
                    throw new IllegalArgumentException("Email address is too long");
                }
                userRepository.findByEmail(newEmail).ifPresent(existing -> {
                    if (!Objects.equals(existing.getId(), user.getId())) {
                        throw new IllegalArgumentException("Email is already in use by another account");
                    }
                });

                // Do not immediately replace verified email. Generate secure verification token.
                byte[] randomBytes = new byte[32];
                secureRandom.nextBytes(randomBytes);
                String rawVerificationToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

                user.setPendingEmail(newEmail);
                user.setEmailVerificationToken(hashToken(rawVerificationToken));
                user.setEmailVerificationExpiry(Instant.now().plusSeconds(86400)); // 24 hours

                sendEmailChangeVerificationEmail(user, newEmail, rawVerificationToken);
            } else if (user.getPendingEmail() != null) {
                user.setPendingEmail(null);
                user.setEmailVerificationToken(null);
                user.setEmailVerificationExpiry(null);
            }
        }

        if (request.getAvatar() != null && !request.getAvatar().isBlank()) {
            String avatar = request.getAvatar().trim();
            if (avatar.length() > 2048) {
                throw new IllegalArgumentException("Avatar URL is too long");
            }
            validateAvatarReference(avatar);
            user.setAvatar(avatar);
        }

        if (request.getGroup() != null) {
            String group = request.getGroup().trim();
            if (group.length() > 100 || hasControlCharacters(group)) {
                throw new IllegalArgumentException("Group must not exceed 100 characters");
            }
            user.setGroup(group);
        }

        if (request.getEmailNotificationsEnabled() != null) {
            user.setEmailNotificationsEnabled(request.getEmailNotificationsEnabled());
        }

        User updatedUser = userRepository.save(user);
        return updatedUser;
    }

    // =========================
    // CHANGE PASSWORD
    // =========================
    public User changePassword(String id, ChangePasswordRequest request, String token) {
        User actor = authenticate(token);
        requireSelf(actor, id);
        if (request == null) {
            throw new IllegalArgumentException("Password change request is required");
        }

        ObjectId objectId = parseObjectId(id);
        User user = userRepository.findById(objectId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String currentPassword = request.getCurrentPassword();
        if (currentPassword == null || currentPassword.isBlank()) {
            throw new IllegalArgumentException("Current password is required");
        }

        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        String newPassword = request.getNewPassword();
        if (newPassword == null) {
            throw new IllegalArgumentException("New password is required");
        }

        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new IllegalArgumentException("New password cannot be the same as the current password");
        }

        if (request.getConfirmPassword() == null || !newPassword.equals(request.getConfirmPassword())) {
            throw new IllegalArgumentException("New password and confirm password do not match");
        }

        validateStrongPassword(newPassword);

        user.setPassword(passwordEncoder.encode(newPassword));
        return userRepository.save(user);
    }

    // =========================
    // UPLOAD AVATAR
    // =========================
    public User uploadAvatar(String id, MultipartFile file, String token) {
        User actor = authenticate(token);
        requireSelf(actor, id);
        ObjectId objectId = parseObjectId(id);
        User user = userRepository.findById(objectId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String avatarUrl = fileStorageService.saveAvatar(id, file);
        String previousAvatar = user.getAvatar();
        user.setAvatar(avatarUrl);

        User savedUser = userRepository.save(user);
        if (previousAvatar != null) {
            fileStorageService.deleteOldAvatar(previousAvatar);
        }
        return savedUser;
    }

    private void requireSelf(User actor, String targetId) {
        if (!actor.getId().equalsIgnoreCase(targetId)) {
            throw new SecurityException("You may only modify your own profile");
        }
    }

    private void validateAvatarReference(String avatar) {
        if (avatar.startsWith("/api/uploads/avatars/")) {
            String filename = avatar.substring("/api/uploads/avatars/".length());
            if (filename.isBlank() || filename.contains("..")
                    || filename.contains("/") || filename.contains("\\")) {
                throw new IllegalArgumentException("Avatar URL is invalid");
            }
            return;
        }
        try {
            URI uri = new URI(avatar);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null) {
                throw new IllegalArgumentException("Avatar must be a secure HTTPS URL or uploaded avatar");
            }
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Avatar URL is invalid");
        }
    }

    private boolean hasControlCharacters(String value) {
        return value.chars().anyMatch(Character::isISOControl);
    }

    private ObjectId parseObjectId(String id) {
        if (id == null || !ObjectId.isValid(id)) {
            throw new IllegalArgumentException("Invalid user id");
        }
        return new ObjectId(id);
    }

    // =========================
    // PASSWORD POLICY VALIDATION
    // =========================
    public static void validateStrongPassword(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters long");
        }
        if (password.chars().noneMatch(Character::isUpperCase)) {
            throw new IllegalArgumentException("Password must contain at least one uppercase letter");
        }
        if (password.chars().noneMatch(Character::isLowerCase)) {
            throw new IllegalArgumentException("Password must contain at least one lowercase letter");
        }
        if (password.chars().noneMatch(Character::isDigit)) {
            throw new IllegalArgumentException("Password must contain at least one number");
        }
        if (password.chars().noneMatch(ch -> !Character.isLetterOrDigit(ch))) {
            throw new IllegalArgumentException("Password must contain at least one special character");
        }
    }

    // =========================
    // EMAIL CHANGE VERIFICATION
    // =========================
    public User verifyEmail(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Verification token is required");
        }

        String hashedToken = hashToken(token.trim());
        User user = userRepository.findAll().stream()
                .filter(u -> hashedToken.equals(u.getEmailVerificationToken()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Invalid or already-used verification link"));

        if (user.getEmailVerificationExpiry() == null || user.getEmailVerificationExpiry().isBefore(Instant.now())) {
            user.setEmailVerificationToken(null);
            user.setEmailVerificationExpiry(null);
            userRepository.save(user);
            throw new IllegalArgumentException("Verification link has expired. Please request a new email change.");
        }

        String newEmail = user.getPendingEmail();
        if (newEmail == null || newEmail.isBlank()) {
            throw new IllegalArgumentException("No pending email verification found");
        }

        userRepository.findByEmail(newEmail).ifPresent(existing -> {
            if (!Objects.equals(existing.getId(), user.getId())) {
                throw new IllegalArgumentException("Email is already in use by another account");
            }
        });

        user.setEmail(newEmail);
        user.setPendingEmail(null);
        user.setEmailVerificationToken(null);
        user.setEmailVerificationExpiry(null);
        return userRepository.save(user);
    }

    public User resendEmailVerification(String id, String token) {
        User actor = authenticate(token);
        requireSelf(actor, id);
        User user = getUserById(id);

        if (user.getPendingEmail() == null || user.getPendingEmail().isBlank()) {
            throw new IllegalArgumentException("No pending email verification found to resend");
        }

        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        String rawVerificationToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        user.setEmailVerificationToken(hashToken(rawVerificationToken));
        user.setEmailVerificationExpiry(Instant.now().plusSeconds(86400));
        sendEmailChangeVerificationEmail(user, user.getPendingEmail(), rawVerificationToken);
        return userRepository.save(user);
    }

    public User cancelEmailVerification(String id, String token) {
        User actor = authenticate(token);
        requireSelf(actor, id);
        User user = getUserById(id);

        user.setPendingEmail(null);
        user.setEmailVerificationToken(null);
        user.setEmailVerificationExpiry(null);
        return userRepository.save(user);
    }

    private void sendEmailChangeVerificationEmail(User user, String newEmail, String rawToken) {
        if (emailService == null) {
            throw new IllegalArgumentException("Email service is not configured. Please try again later.");
        }

        String verificationLink = (frontendUrl != null ? frontendUrl : "http://localhost:3000")
                + "/profile?verifyEmailToken=" + rawToken;
        String htmlBody = "<p>Hello " + escapeHtml(user.getName()) + ",</p>"
                + "<p>You requested to change your email address to " + escapeHtml(newEmail) + ".</p>"
                + "<p><a href=\\"" + escapeHtml(verificationLink) + "\\">Verify your new email address</a></p>"
                + "<p>This verification link expires in 24 hours.</p>"
                + "<p>If you did not request this change, you can safely ignore this email.</p>";

        boolean sent = emailService.sendEmail(
                newEmail,
                "Jira Clone - Verify Your New Email Address",
                htmlBody
        );
        if (!sent) {
            throw new IllegalArgumentException(
                    "Verification email could not be sent. Please check the email service configuration and try again."
            );
        }
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\\\"", "&quot;")
                .replace("'", "&#39;");
    }

    // =========================
    // ACCOUNT REACTIVATION
    // =========================
    public User reactivateAccount(LoginRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Reactivation request is required");
        }
        String email = request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        String password = request.getPassword();
        if (email.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("Email and password are required");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new IllegalArgumentException("Invalid credentials");
        }
        if (user.isActive()) {
            throw new IllegalArgumentException("This account is already active. Please log in.");
        }
        user.setActive(true);
        user.setToken(jwtService.generateToken(user));
        return userRepository.save(user);
    }

    // =========================
    // ACCOUNT DEACTIVATION
    // =========================
    public void deactivateAccount(String id, String currentPassword, String token) {
        User actor = authenticate(token);
        requireSelf(actor, id);

        if (currentPassword == null || currentPassword.isBlank()) {
            throw new IllegalArgumentException("Current password is required to deactivate your account");
        }

        ObjectId objectId = parseObjectId(id);
        User user = userRepository.findById(objectId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        user.setActive(false);
        userRepository.save(user);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("Error hashing verification token", e);
        }
    }
}
