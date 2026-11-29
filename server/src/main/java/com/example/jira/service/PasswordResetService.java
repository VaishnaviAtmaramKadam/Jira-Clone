package com.example.jira.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.example.jira.model.User;
import com.example.jira.repository.UserRepository;

@Service
public class PasswordResetService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @Value("${spring.mail.username}")
    private String senderEmail;

    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JavaMailSender mailSender) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
    }

    public void sendResetEmail(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            byte[] randomBytes = new byte[32];
            secureRandom.nextBytes(randomBytes);

            String token = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(randomBytes);

            user.setPasswordResetToken(hashToken(token));
            user.setPasswordResetExpiry(Instant.now().plusSeconds(900));
            userRepository.save(user);

            String resetLink = frontendUrl
                    + "/reset-password?token=" + token;

            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(senderEmail);
            message.setTo(user.getEmail());
            message.setSubject("Jira Clone - Password Reset");
            message.setText(
                    "Hello " + user.getName() + ",\n\n"
                    + "Click the link below to reset your password:\n\n"
                    + resetLink + "\n\n"
                    + "This link expires in 15 minutes.\n"
                    + "If you did not request this, ignore this email."
            );

            mailSender.send(message);
        });
    }

    public boolean verifyResetToken(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }

        String hashedToken = hashToken(token);
        return userRepository.findAll().stream()
                .filter(u -> hashedToken.equals(u.getPasswordResetToken()))
                .anyMatch(u -> u.getPasswordResetExpiry() != null && u.getPasswordResetExpiry().isAfter(Instant.now()));
    }

    public void resetPassword(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Invalid or expired reset link");
        }

        if (newPassword == null || newPassword.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters");
        }

        String hashedToken = hashToken(token);

        User user = userRepository.findAll().stream()
                .filter(u -> hashedToken.equals(u.getPasswordResetToken()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired reset link"));

        if (user.getPasswordResetExpiry() == null
                || user.getPasswordResetExpiry().isBefore(Instant.now())) {
            throw new IllegalArgumentException("Invalid or expired reset link");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpiry(null);

        userRepository.save(user);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("Unable to process reset token", e);
        }
    }
}
