package com.example.jira.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import com.example.jira.dto.UpdateProfileRequest;
import com.example.jira.model.User;
import com.example.jira.service.PasswordResetService;
import com.example.jira.service.GoogleAuthService;
import com.example.jira.service.UserService;

@ExtendWith(MockitoExtension.class)
class UsercontrollerTest {

    @Mock
    private UserService userService;
    @Mock
    private PasswordResetService passwordResetService;
    @Mock
    private GoogleAuthService googleAuthService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        Usercontroller controller = new Usercontroller(userService, passwordResetService, googleAuthService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void byIdProfileRejectsMissingAuthentication() throws Exception {
        when(userService.getUserProfile(anyString(), isNull()))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED));

        mockMvc.perform(get("/api/users/{id}", new ObjectId().toHexString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void byIdProfileReturnsOnlyAssigneeDisplayFieldsToAuthenticatedUser() throws Exception {
        String id = new ObjectId().toHexString();
        User user = new User();
        user.setId(new ObjectId(id));
        user.setName("Team Member");
        user.setEmail("member@example.com");
        user.setAvatar("https://example.com/avatar.png");
        user.setRole("ADMIN");
        when(userService.getUserProfile(id, "valid-token")).thenReturn(user);

        mockMvc.perform(get("/api/users/{id}", id).header("Authorization", "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Team Member"))
                .andExpect(jsonPath("$.email").value("member@example.com"))
                .andExpect(jsonPath("$.avatar").value("https://example.com/avatar.png"))
                .andExpect(jsonPath("$.role").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void profileUpdatePassesBearerTokenAndReturnsNoToken() throws Exception {
        String id = new ObjectId().toHexString();
        User updated = new User();
        updated.setId(new ObjectId(id));
        updated.setName("Updated Name");
        updated.setEmail("member@example.com");
        updated.setRole("USER");
        when(userService.updateProfile(eq(id), any(UpdateProfileRequest.class), eq("valid-token")))
                .thenReturn(updated);

        mockMvc.perform(put("/api/users/{id}", id)
                        .header("Authorization", "Bearer valid-token")
                        .contentType("application/json")
                        .content("{\"name\":\"Updated Name\",\"role\":\"ADMIN\",\"password\":\"forged\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());

        verify(userService).updateProfile(eq(id), any(UpdateProfileRequest.class), eq("valid-token"));
    }

    @Test
    void profileUpdateReturnsForbiddenWhenServiceRejectsAnotherUser() throws Exception {
        String id = new ObjectId().toHexString();
        when(userService.updateProfile(eq(id), any(UpdateProfileRequest.class), eq("valid-token")))
                .thenThrow(new SecurityException("You may only modify your own profile"));

        mockMvc.perform(put("/api/users/{id}", id)
                        .header("Authorization", "Bearer valid-token")
                        .contentType("application/json")
                        .content("{\"name\":\"Changed Name\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("You may only modify your own profile")));
    }
}
