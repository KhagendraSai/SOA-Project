package com.school.result.controller;

import com.school.result.config.ResultSecurityConfig;
import com.school.result.dto.*;
import com.school.result.exception.DuplicateResourceException;
import com.school.result.exception.ResourceNotFoundException;
import com.school.result.exception.ServiceUnavailableException;
import com.school.result.service.DashboardService;
import com.school.result.service.ResultService;
import com.school.result.support.TestJwt;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {ResultController.class, DashboardController.class})
@Import(ResultSecurityConfig.class)
class ResultControllerTest {

    private static final String BODY = """
            {"studentrollnumber":"21CS001","subject":"Data Structures","grade":"A+",
             "academicYear":"2025-2026","semester":3}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ResultService resultService;

    @MockBean
    private DashboardService dashboardService;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static RequestPostProcessor faculty() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_FACULTY"));
    }

    private static ResultResponse sample() {
        return new ResultResponse(5L, "21CS001", "Data Structures", "A+", "2025-2026", 3);
    }

    @Test
    void facultyAddsResult201() throws Exception {
        when(resultService.create(any())).thenReturn(sample());

        mockMvc.perform(post("/api/results").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultId").value(5))
                .andExpect(jsonPath("$.grade").value("A+"));
    }

    @Test
    void invalidGradeSemesterAndYearReturn400() throws Exception {
        mockMvc.perform(post("/api/results").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentrollnumber":"21CS001","subject":"DS","grade":"Z",
                                 "academicYear":"2025/26","semester":9}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.grade").value("Grade must be one of O, A+, A, B+, B, C, P, F"))
                .andExpect(jsonPath("$.validationErrors.semester").value("Semester must be between 1 and 8"))
                .andExpect(jsonPath("$.validationErrors.academicYear").exists());
        verify(resultService, never()).create(any());
    }

    @Test
    void missingFieldsReturn400() throws Exception {
        mockMvc.perform(post("/api/results").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.studentrollnumber").exists())
                .andExpect(jsonPath("$.validationErrors.subject").exists())
                .andExpect(jsonPath("$.validationErrors.grade").exists())
                .andExpect(jsonPath("$.validationErrors.academicYear").exists())
                .andExpect(jsonPath("$.validationErrors.semester").exists());
    }

    @Test
    void duplicateResultReturns409() throws Exception {
        when(resultService.create(any())).thenThrow(new DuplicateResourceException("Result already exists"));

        mockMvc.perform(post("/api/results").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict());
    }

    @Test
    void nonexistentStudentReturns404() throws Exception {
        when(resultService.create(any()))
                .thenThrow(new ResourceNotFoundException("Student with roll number 21CS001 not found"));

        mockMvc.perform(post("/api/results").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void queriesBySemesterAndAcademicYear() throws Exception {
        when(resultService.getBySemester(3)).thenReturn(List.of(sample()));
        when(resultService.getByAcademicYear("2025-2026")).thenReturn(List.of(sample()));

        mockMvc.perform(get("/api/results/semester/3").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].semester").value(3));
        mockMvc.perform(get("/api/results/academic-year/2025-2026").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].academicYear").value("2025-2026"));
    }

    @Test
    void transcriptEndpoint() throws Exception {
        StudentDto student = new StudentDto(1L, "21CS001", "Ananya Sharma", 2, "CSE");
        SemesterRecord sem = new SemesterRecord("2025-2026", 3,
                List.of(new SubjectGrade(5L, "Data Structures", "A+", 9, "PASS")), 9.0, 1, 0);
        when(resultService.getTranscript("21CS001")).thenReturn(
                new TranscriptResponse(student, List.of(sem), 1, 1, 0, 9.0, "FIRST CLASS WITH DISTINCTION",
                        LocalDateTime.now()));

        mockMvc.perform(get("/api/results/student/21CS001/transcript").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cgpa").value(9.0))
                .andExpect(jsonPath("$.semesters[0].subjects[0].gradePoints").value(9));
    }

    @Test
    void facultyCannotDeleteResult403() throws Exception {
        mockMvc.perform(delete("/api/results/5").with(faculty()))
                .andExpect(status().isForbidden());
        verify(resultService, never()).delete(any());
    }

    @Test
    void adminDeletesResult200() throws Exception {
        mockMvc.perform(delete("/api/results/5").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Result with ID 5 deleted successfully"));
    }

    @Test
    void invalidTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/results").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void realAdminTokenIsAccepted() throws Exception {
        when(resultService.getAll()).thenReturn(List.of(sample()));

        mockMvc.perform(get("/api/results").header("Authorization", "Bearer " + TestJwt.valid(jwtSecret, "ADMIN")))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ dashboard

    @Test
    void dashboardEndpoint() throws Exception {
        StudentDto student = new StudentDto(1L, "21CS001", "Ananya Sharma", 2, "CSE");
        PerformanceSummary summary = new PerformanceSummary(9.0, "FIRST CLASS WITH DISTINCTION", 90.0,
                "SATISFACTORY", 1, 1, 0, List.of(), List.of("Data Structures"), "EXCELLENT", List.of());
        when(dashboardService.getDashboard("21CS001")).thenReturn(new StudentDashboardResponse(
                student, null, List.of(), List.of(), summary, List.of(), LocalDateTime.now()));

        mockMvc.perform(get("/api/dashboard/student/21CS001").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.rollnumber").value("21CS001"))
                .andExpect(jsonPath("$.performanceSummary.overallRating").value("EXCELLENT"));
    }

    @Test
    void dashboardForUnknownStudentReturns404() throws Exception {
        when(dashboardService.getDashboard("NOPE001"))
                .thenThrow(new ResourceNotFoundException("Student with roll number NOPE001 not found"));

        mockMvc.perform(get("/api/dashboard/student/NOPE001").with(admin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void dashboardWhenStudentServiceDownReturns503() throws Exception {
        when(dashboardService.getDashboard("21CS001"))
                .thenThrow(new ServiceUnavailableException("Student Service is currently unavailable."));

        mockMvc.perform(get("/api/dashboard/student/21CS001").with(admin()))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void dashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/dashboard/student/21CS001"))
                .andExpect(status().isUnauthorized());
    }
}
