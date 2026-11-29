package com.example.jira.service;

import com.example.jira.model.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "a-test-only-signing-secret-with-32-bytes-minimum";
    private final JwtService jwtService = new JwtService();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(jwtService, "secretKey", SECRET);
        ReflectionTestUtils.setField(jwtService, "expirationMs", 60_000L);
    }

    @Test
    void generatedTokenWithExpirationAndObjectIdSubjectIsAccepted() {
        User user = new User();
        user.setId(new ObjectId());
        user.setEmail("test@example.invalid");
        user.setName("Test");
        user.setRole("MEMBER");

        assertTrue(jwtService.validateToken(jwtService.generateToken(user)));
    }

    @Test
    void tokenWithoutExpirationIsRejected() throws Exception {
        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", new ObjectId().toHexString());

        assertFalse(jwtService.validateToken(signToken(claims, "HS256")));
    }

    @Test
    void tokenWithInvalidSubjectOrAlgorithmIsRejected() throws Exception {
        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", "not-an-object-id");
        claims.put("exp", System.currentTimeMillis() / 1000 + 60);
        assertFalse(jwtService.validateToken(signToken(claims, "HS256")));

        claims.put("sub", new ObjectId().toHexString());
        assertFalse(jwtService.validateToken(signToken(claims, "none")));
    }

    @Test
    void weakSigningSecretFailsConfigurationValidation() {
        ReflectionTestUtils.setField(jwtService, "secretKey", "too-short");

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, jwtService::validateConfiguration);
    }

    private String signToken(Map<String, Object> claims, String algorithm) throws Exception {
        Map<String, Object> header = Map.of("alg", algorithm, "typ", "JWT");
        String encodedHeader = encode(objectMapper.writeValueAsBytes(header));
        String encodedClaims = encode(objectMapper.writeValueAsBytes(claims));
        String content = encodedHeader + "." + encodedClaims;

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = encode(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        return content + "." + signature;
    }

    private String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
