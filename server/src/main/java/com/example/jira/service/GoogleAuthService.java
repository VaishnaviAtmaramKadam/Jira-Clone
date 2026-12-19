package com.example.jira.service;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.model.User;
import com.example.jira.repository.UserRepository;

@Service
public class GoogleAuthService {
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final RestClient restClient = RestClient.create();

    @Value("${google.client-id:}")
    private String googleClientId;

    public GoogleAuthService(UserRepository userRepository, JwtService jwtService) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    private boolean isTokenNotExpired(Object expiry) {
        try { return expiry != null && Long.parseLong(String.valueOf(expiry)) > System.currentTimeMillis() / 1000L; }
        catch (NumberFormatException ex) { return false; }
    }

    public User loginWithGoogle(String credential) {
        if (credential == null || credential.isBlank() || googleClientId == null || googleClientId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google sign-in is not configured");
        }

        Map<?, ?> claims;
        try {
            claims = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={token}", credential)
                    .retrieve()
                    .body(Map.class);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google credential could not be verified");
        }

        if (claims == null
                || !googleClientId.equals(claims.get("aud"))
                || !( "https://accounts.google.com".equals(claims.get("iss")) || "accounts.google.com".equals(claims.get("iss")) )
                || !isTokenNotExpired(claims.get("exp"))
                || !"true".equalsIgnoreCase(String.valueOf(claims.get("email_verified")))
                || claims.get("sub") == null
                || claims.get("email") == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or unverified Google account");
        }

        String googleId = String.valueOf(claims.get("sub"));
        String email = String.valueOf(claims.get("email")).trim().toLowerCase();
        String name = claims.get("name") != null ? String.valueOf(claims.get("name")) : email;
        String picture = claims.get("picture") != null ? String.valueOf(claims.get("picture")) : "";

        User user = userRepository.findByGoogleId(googleId).orElseGet(() -> {
            User existing = userRepository.findByEmail(email).orElse(null);
            if (existing != null) {
                if (!existing.isActive()) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is deactivated. Reactivate it first.");
                }
                if (existing.getGoogleId() != null && !existing.getGoogleId().equals(googleId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "This account is linked to another Google identity");
                }
                existing.setGoogleId(googleId);
                return userRepository.save(existing);
            }

            User created = new User();
            created.setName(name.length() >= 2 ? name : email);
            created.setEmail(email);
            created.setRole("USER");
            created.setAvatar(picture.isBlank() ? "https://i.pravatar.cc/150?u=" + email : picture);
            created.setGoogleId(googleId);
            return userRepository.save(created);
        });

        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is deactivated. Reactivate it first.");
        }
        user.setToken(jwtService.generateToken(user));
        return user;
    }
}
