package com.backend.wms.controller;

import com.backend.wms.dto.AuthResponse;
import com.backend.wms.dto.LoginRequest;
import com.backend.wms.dto.RegisterRequest;
import com.backend.wms.entity.User;
import com.backend.wms.repository.UserRepository;
import com.backend.wms.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcWebTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Transactional
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private static final String EXISTING_USERNAME = "auth_test_user";
    private static final String EXISTING_EMAIL = "auth_test@wms.pl";
    private static final String RAW_PASSWORD = "StrongPassword123!";

    @BeforeEach
    void setUp() {
        User existingUser = User.builder()
                .username(EXISTING_USERNAME)
                .email(EXISTING_EMAIL)
                .passwordHash(passwordEncoder.encode(RAW_PASSWORD))
                .role("MANAGER")
                .enabled(true)
                .build();
        userRepository.save(existingUser);
    }

    @Test
    void shouldRegisterNewUser() throws Exception {
        var request = new RegisterRequest(
                "new_worker_it",
                "new_worker_it@wms.pl",
                "SecretPass123!",
                null
        );

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(content().string("Registration completed"));

        User savedUser = userRepository.findByUsername("new_worker_it").orElseThrow();
        assertThat(savedUser.getEmail()).isEqualTo("new_worker_it@wms.pl");
        assertThat(savedUser.getRole()).isEqualTo("WORKER");
        assertThat(savedUser.isEnabled()).isTrue();
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("SecretPass123!");
        assertThat(passwordEncoder.matches("SecretPass123!", savedUser.getPasswordHash())).isTrue();
    }

    @Test
    void shouldLoginAndReturnValidJwtToken() throws Exception {
        var loginRequest = new LoginRequest(EXISTING_USERNAME, RAW_PASSWORD);

        String responseJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value(EXISTING_USERNAME))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        AuthResponse authResponse = objectMapper.readValue(responseJson, AuthResponse.class);

        assertThat(jwtTokenProvider.validateToken(authResponse.token())).isTrue();
        assertThat(jwtTokenProvider.getUsernameFromToken(authResponse.token())).isEqualTo(EXISTING_USERNAME);
        assertThat(jwtTokenProvider.getRoleFromToken(authResponse.token())).isEqualTo("MANAGER");
    }

    @Test
    void shouldReturnUnauthorizedForInvalidPassword() throws Exception {
        var invalidLogin = new LoginRequest(EXISTING_USERNAME, "WrongPassword!");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidLogin)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnConflictWhenUsernameAlreadyExists() throws Exception {
        var duplicateRequest = new RegisterRequest(
                EXISTING_USERNAME,
                "another_email@wms.pl",
                "SecretPass123!",
                null
        );

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateRequest)))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldLoginUsingWebTestClient() {
        WebTestClient client = MockMvcWebTestClient.bindToApplicationContext(context)
                .apply(springSecurity())
                .build();

        var loginRequest = new LoginRequest(EXISTING_USERNAME, RAW_PASSWORD);

        client.post()
                .uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(loginRequest)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.token").isNotEmpty()
                .jsonPath("$.username").isEqualTo(EXISTING_USERNAME)
                .jsonPath("$.role").isEqualTo("MANAGER");
    }
}
