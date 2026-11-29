package com.example.jira.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.jira.model.User;
import com.example.jira.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private JavaMailSender mailSender;

    private PasswordEncoder passwordEncoder;
    private PasswordResetService passwordResetService;

    private User testUser;
    private String plainToken;
    private String hashedToken;

    @BeforeEach
    void setUp() throws Exception {
        passwordEncoder = new BCryptPasswordEncoder();
        passwordResetService = new PasswordResetService(userRepository, passwordEncoder, mailSender);

        plainToken = "sample-reset-token-12345";
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(plainToken.getBytes(StandardCharsets.UTF_8));
        hashedToken = Base64.getEncoder().encodeToString(hash);

        testUser = new User();
        testUser.setId(new ObjectId());
        testUser.setEmail("test@example.com");
        testUser.setPassword(passwordEncoder.encode("oldPassword123"));
        testUser.setPasswordResetToken(hashedToken);
        testUser.setPasswordResetExpiry(Instant.now().plusSeconds(900)); // 15 mins in future
    }

    @Test
    void testVerifyResetToken_Valid_ReturnsTrue() {
        when(userRepository.findAll()).thenReturn(List.of(testUser));

        boolean isValid = passwordResetService.verifyResetToken(plainToken);

        assertTrue(isValid);
    }

    @Test
    void testVerifyResetToken_Expired_ReturnsFalse() {
        testUser.setPasswordResetExpiry(Instant.now().minusSeconds(10)); // expired
        when(userRepository.findAll()).thenReturn(List.of(testUser));

        boolean isValid = passwordResetService.verifyResetToken(plainToken);

        assertFalse(isValid);
    }

    @Test
    void testVerifyResetToken_InvalidToken_ReturnsFalse() {
        when(userRepository.findAll()).thenReturn(List.of(testUser));

        boolean isValid = passwordResetService.verifyResetToken("wrong-token");

        assertFalse(isValid);
    }

    @Test
    void testVerifyResetToken_BlankOrNull_ReturnsFalse() {
        assertFalse(passwordResetService.verifyResetToken(null));
        assertFalse(passwordResetService.verifyResetToken("   "));
    }

    @Test
    void testResetPassword_Success() {
        when(userRepository.findAll()).thenReturn(List.of(testUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        passwordResetService.resetPassword(plainToken, "brandNewPass123");

        assertTrue(passwordEncoder.matches("brandNewPass123", testUser.getPassword()));
        assertNull(testUser.getPasswordResetToken());
        assertNull(testUser.getPasswordResetExpiry());
        verify(userRepository).save(testUser);
    }

    @Test
    void testResetPassword_ExpiredToken_Throws() {
        testUser.setPasswordResetExpiry(Instant.now().minusSeconds(60));
        when(userRepository.findAll()).thenReturn(List.of(testUser));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> passwordResetService.resetPassword(plainToken, "newPassword123"));
        assertEquals("Invalid or expired reset link", ex.getMessage());
    }

    @Test
    void testResetPassword_ShortPassword_Throws() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> passwordResetService.resetPassword(plainToken, "123"));
        assertEquals("Password must be at least 6 characters", ex.getMessage());
    }
}
