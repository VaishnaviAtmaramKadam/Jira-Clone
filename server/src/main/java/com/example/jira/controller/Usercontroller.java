package com.example.jira.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.jira.dto.ChangePasswordRequest;
import com.example.jira.dto.LoginRequest;
import com.example.jira.dto.GoogleLoginRequest;
import com.example.jira.service.GoogleAuthService;
import com.example.jira.dto.SignupRequest;
import com.example.jira.dto.UpdateProfileRequest;
import com.example.jira.dto.UserProfileResponse;
import com.example.jira.dto.UserSummaryResponse;
import com.example.jira.model.User;
import com.example.jira.service.PasswordResetService;
import com.example.jira.service.UserService;
import org.springframework.web.multipart.MultipartFile;

@CrossOrigin(origins = "*")
@RestController
@RequestMapping("/api/users")
public class Usercontroller {

    private final UserService userService;
    private final PasswordResetService passwordResetService;
    private final GoogleAuthService googleAuthService;

    public Usercontroller(
            UserService userService,
            PasswordResetService passwordResetService,
            GoogleAuthService googleAuthService) {
        this.userService = userService;
        this.passwordResetService = passwordResetService;
        this.googleAuthService = googleAuthService;
    }

    // =========================
    // EXCEPTION HANDLERS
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
    // SIGNUP
    // =========================
    @PostMapping("/signup")
    public User signup(@RequestBody SignupRequest signupRequest) {
        return userService.signup(signupRequest);
    }

    // =========================
    // LOGIN
    // =========================
    @PostMapping("/login")
    public User login(@RequestBody LoginRequest loginRequest) {
        return userService.login(loginRequest);
    }

    @PostMapping("/google-login")
    public User googleLogin(@RequestBody GoogleLoginRequest request) {
        return googleAuthService.loginWithGoogle(request != null ? request.getCredential() : null);
    }

    // =========================
    // GET CURRENT USER (/me)
    // =========================
    @GetMapping("/me")
    public UserProfileResponse getCurrentUser(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        return UserProfileResponse.from(userService.authenticate(token));
    }

    // =========================
    // GET USER BY ID
    // =========================
    @GetMapping("/{id}")
    public UserSummaryResponse getUserById(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return UserSummaryResponse.from(userService.getUserProfile(id, extractToken(authHeader)));
    }

    // =========================
    // EDIT PROFILE
    // =========================
    @PutMapping("/{id}")
    public UserProfileResponse editProfile(
            @PathVariable String id,
            @RequestBody UpdateProfileRequest request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        return UserProfileResponse.from(userService.updateProfile(id, request, token));
    }

    // =========================
    // UPLOAD AVATAR
    // =========================
    @PostMapping("/{id}/avatar")
    public UserProfileResponse uploadAvatar(
            @PathVariable String id,
            @RequestParam("file") MultipartFile file,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        return UserProfileResponse.from(userService.uploadAvatar(id, file, token));
    }

    // =========================
    // CHANGE PASSWORD
    // =========================
    @PutMapping("/{id}/change-password")
    public Map<String, String> changePassword(
            @PathVariable String id,
            @RequestBody ChangePasswordRequest request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        userService.changePassword(id, request, token);
        return Map.of("message", "Password changed successfully");
    }

    // =========================
    // FORGOT PASSWORD
    // =========================
    @PostMapping("/forgot-password")
    public Map<String, String> forgotPassword(@RequestBody Map<String, String> request) {
        String email = request.get("email");
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }

        passwordResetService.sendResetEmail(email.trim());

        return Map.of(
                "message",
                "If an account exists with this email, a password reset link will be sent."
        );
    }

    // =========================
    // VERIFY RESET TOKEN
    // =========================
    @GetMapping("/verify-reset-token")
    public Map<String, Object> verifyResetToken(@RequestParam String token) {
        boolean valid = passwordResetService.verifyResetToken(token);
        return Map.of("valid", valid);
    }

    // =========================
    // RESET PASSWORD
    // =========================
    @PostMapping("/reset-password")
    public Map<String, String> resetPassword(@RequestBody Map<String, String> request) {
        String token = request.get("token");
        String newPassword = request.get("newPassword");

        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token is required");
        }
        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters");
        }

        passwordResetService.resetPassword(token, newPassword);

        return Map.of("message", "Password reset successful. Please login.");
    }

    // =========================
    // VERIFY EMAIL CHANGE
    // =========================
    @PostMapping("/verify-email")
    public UserProfileResponse verifyEmail(
            @RequestParam(required = false) String token,
            @RequestBody(required = false) Map<String, String> request) {
        String effectiveToken = token;
        if ((effectiveToken == null || effectiveToken.isBlank()) && request != null) {
            effectiveToken = request.get("token");
        }
        return UserProfileResponse.from(userService.verifyEmail(effectiveToken));
    }

    @PostMapping("/{id}/resend-email-verification")
    public UserProfileResponse resendEmailVerification(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        return UserProfileResponse.from(userService.resendEmailVerification(id, token));
    }

    @PostMapping("/{id}/cancel-email-verification")
    public UserProfileResponse cancelEmailVerification(
            @PathVariable String id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        return UserProfileResponse.from(userService.cancelEmailVerification(id, token));
    }

    // =========================
    // ACCOUNT REACTIVATION
    // =========================
    @PostMapping("/reactivate")
    public User reactivateAccount(@RequestBody LoginRequest request) {
        return userService.reactivateAccount(request);
    }

    // =========================
    // ACCOUNT DEACTIVATION
    // =========================
    @PostMapping("/{id}/deactivate")
    public Map<String, String> deactivateAccount(
            @PathVariable String id,
            @RequestBody(required = false) Map<String, String> request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        String token = extractToken(authHeader);
        String currentPassword = null;
        if (request != null) {
            currentPassword = request.get("currentPassword");
            if (currentPassword == null) {
                currentPassword = request.get("password");
            }
        }
        userService.deactivateAccount(id, currentPassword, token);
        return Map.of("message", "Account successfully deactivated");
    }

    private String extractToken(String authHeader) {
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = authHeader.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }
}
