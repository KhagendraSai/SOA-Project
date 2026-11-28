package com.school.student;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full CRUD lifecycle through controller -> service -> repository -> H2.
 */
@SpringBootTest
@AutoConfigureMockMvc
class StudentCrudIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    @Test
    void studentCrudLifecycle() throws Exception {
        String created = mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rollnumber":"22me007","name":"Kiran Patel","yearOfStudy":1,"branch":"Mechanical"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rollnumber").value("22ME007"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).get("studentId").asLong();

        mockMvc.perform(get("/api/students/" + id).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kiran Patel"));

        mockMvc.perform(get("/api/students/roll/22ME007").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(id));

        // duplicate roll number (case-insensitive) -> 409
        mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rollnumber":"22ME007","name":"Someone Else","yearOfStudy":2,"branch":"Civil"}
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/students/" + id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rollnumber":"22ME007","name":"Kiran Patel","yearOfStudy":2,"branch":"Mechanical"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.yearOfStudy").value(2));

        mockMvc.perform(delete("/api/students/" + id).with(admin()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/students/" + id).with(admin()))
                .andExpect(status().isNotFound());
    }
}
