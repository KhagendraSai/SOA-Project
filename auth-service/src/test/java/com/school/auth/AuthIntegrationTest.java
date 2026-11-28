package com.school.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test of the auth service against an in-memory H2 database:
 * registration, BCrypt storage, login, JWT issuing and role checks.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String register(String username, String role, String bearer) throws Exception {
        var request = post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","email":"%s@edupulse.edu","password":"Secret@123","role":"%s"}
                        """.formatted(username, username, role));
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return mockMvc.perform(request).andReturn().getResponse().getStatus() + "";
    }

    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"Secret@123\"}".formatted(username)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("token").asText();
    }

    @Test
    void completeRegistrationLoginAndAuthorizationFlow() throws Exception {
        // Bootstrap admin can register without a token
        assertThat(register("it.admin", "ADMIN", null)).isEqualTo("201");
        // Duplicate username -> 409
        assertThat(register("it.admin", "ADMIN", null)).isEqualTo("409");
        // A second admin without an ADMIN token -> 403
        assertThat(register("it.admin2", "ADMIN", null)).isEqualTo("403");
        // Faculty can self-register
        assertThat(register("it.faculty", "FACULTY", null)).isEqualTo("201");

        String adminToken = login("it.admin");
        String facultyToken = login("it.faculty");

        // An admin can create another admin
        assertThat(register("it.admin2", "ADMIN", adminToken)).isEqualTo("201");

        // Users endpoint: admin OK and never exposes password hashes
        mockMvc.perform(get("/api/auth/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].password").doesNotExist());

        // Faculty is forbidden
        mockMvc.perform(get("/api/auth/users").header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isForbidden());

        // /me resolves the token owner
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + facultyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("it.faculty"))
                .andExpect(jsonPath("$.role").value("FACULTY"));
    }

    @Test
    void loginWithWrongPasswordReturns401() throws Exception {
        assertThat(register("it.wrongpass", "FACULTY", null)).isEqualTo("201");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"it.wrongpass\",\"password\":\"Wrong@123\"}"))
                .andExpect(status().isUnauthorized());
    }
}
