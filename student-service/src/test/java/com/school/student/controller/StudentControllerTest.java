package com.school.student.controller;

import com.school.student.config.SecurityConfig;
import com.school.student.dto.StudentResponse;
import com.school.student.exception.DuplicateResourceException;
import com.school.student.exception.ResourceNotFoundException;
import com.school.student.service.StudentService;
import com.school.student.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(StudentController.class)
@Import(SecurityConfig.class)
class StudentControllerTest {

    private static final String VALID_BODY = """
            {"rollnumber":"21CS001","name":"Ananya Sharma","yearOfStudy":2,"branch":"Computer Science"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private StudentService service;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static RequestPostProcessor faculty() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_FACULTY"));
    }

    private static StudentResponse sample() {
        return new StudentResponse(1L, "21CS001", "Ananya Sharma", 2, "Computer Science");
    }

    @Test
    void adminCreatesStudent201() throws Exception {
        when(service.createStudent(any())).thenReturn(sample());

        mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/students/1")))
                .andExpect(jsonPath("$.studentId").value(1))
                .andExpect(jsonPath("$.rollnumber").value("21CS001"))
                .andExpect(jsonPath("$.yearOfStudy").value(2));
    }

    @Test
    void invalidYearOfStudyReturns400() throws Exception {
        mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rollnumber":"21CS001","name":"Ananya Sharma","yearOfStudy":5,"branch":"CSE"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.yearOfStudy").value("Year of study must be 1, 2, 3 or 4"));
        verify(service, never()).createStudent(any());
    }

    @Test
    void missingMandatoryFieldsReturn400() throws Exception {
        mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.rollnumber").exists())
                .andExpect(jsonPath("$.validationErrors.name").exists())
                .andExpect(jsonPath("$.validationErrors.yearOfStudy").exists())
                .andExpect(jsonPath("$.validationErrors.branch").exists());
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rollnumber\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed JSON request body"));
    }

    @Test
    void nonNumericYearOfStudyReturns400() throws Exception {
        mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rollnumber":"21CS001","name":"Ananya Sharma","yearOfStudy":"two","branch":"CSE"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value 'two' for field 'yearOfStudy'"));
    }

    @Test
    void duplicateRollNumberReturns409() throws Exception {
        when(service.createStudent(any()))
                .thenThrow(new DuplicateResourceException("Student with roll number 21CS001 already exists"));

        mockMvc.perform(post("/api/students").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void facultyCannotCreateStudent403() throws Exception {
        mockMvc.perform(post("/api/students").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isForbidden());
        verify(service, never()).createStudent(any());
    }

    @Test
    void facultyCannotDeleteStudent403() throws Exception {
        mockMvc.perform(delete("/api/students/1").with(faculty()))
                .andExpect(status().isForbidden());
        verify(service, never()).deleteStudent(any());
    }

    @Test
    void facultyCanReadStudents200() throws Exception {
        when(service.getAllStudents()).thenReturn(List.of(sample()));

        mockMvc.perform(get("/api/students").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rollnumber").value("21CS001"));
    }

    @Test
    void getByRollNumber200() throws Exception {
        when(service.getStudentByRollnumber("21CS001")).thenReturn(sample());

        mockMvc.perform(get("/api/students/roll/21CS001").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ananya Sharma"));
    }

    @Test
    void unknownStudentReturns404() throws Exception {
        when(service.getStudent(99L)).thenThrow(new ResourceNotFoundException("Student with ID 99 not found"));

        mockMvc.perform(get("/api/students/99").with(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student with ID 99 not found"));
    }

    @Test
    void nonNumericIdReturns400() throws Exception {
        mockMvc.perform(get("/api/students/abc").with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminUpdatesAndDeletesStudent() throws Exception {
        when(service.updateStudent(eq(1L), any())).thenReturn(sample());

        mockMvc.perform(put("/api/students/1").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/students/1").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Student with ID 1 deleted successfully"));
        verify(service).deleteStudent(1L);
    }

    // ---- real JWT validation by the resource server -------------------------------------------

    @Test
    void requestWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/students"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Missing or invalid JWT token"));
    }

    @Test
    void requestWithGarbageTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/students").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid JWT token"));
    }

    @Test
    void requestWithExpiredTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/students")
                        .header("Authorization", "Bearer " + TestJwt.expired(jwtSecret, "ADMIN")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));
    }

    @Test
    void tokenSignedWithWrongSecretReturns401() throws Exception {
        String forged = TestJwt.valid("A-Totally-Different-Secret-Key-That-Is-Long-Enough", "ADMIN");

        mockMvc.perform(get("/api/students").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void realFacultyTokenIsAcceptedForReads() throws Exception {
        when(service.getAllStudents()).thenReturn(List.of(sample()));

        mockMvc.perform(get("/api/students")
                        .header("Authorization", "Bearer " + TestJwt.valid(jwtSecret, "FACULTY")))
                .andExpect(status().isOk());
    }

    @Test
    void realFacultyTokenIsRejectedForWrites() throws Exception {
        mockMvc.perform(post("/api/students")
                        .header("Authorization", "Bearer " + TestJwt.valid(jwtSecret, "FACULTY"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isForbidden());
    }
}
