package com.school.attendance.controller;

import com.school.attendance.config.AttendanceSecurityConfig;
import com.school.attendance.dto.AttendancePercentageResponse;
import com.school.attendance.dto.AttendanceResponse;
import com.school.attendance.exception.DuplicateResourceException;
import com.school.attendance.exception.ResourceNotFoundException;
import com.school.attendance.exception.ServiceUnavailableException;
import com.school.attendance.service.AttendanceService;
import com.school.attendance.support.TestJwt;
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

import java.time.LocalDate;
import java.util.List;

import static com.school.attendance.entity.AttendanceStatus.PRESENT;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AttendanceController.class)
@Import(AttendanceSecurityConfig.class)
class AttendanceControllerTest {

    private static final String BODY = """
            {"studentrollnumber":"21CS001","subject":"Data Structures","date":"2026-01-12","status":"PRESENT"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AttendanceService service;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static RequestPostProcessor faculty() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_FACULTY"));
    }

    private static AttendanceResponse sample() {
        return new AttendanceResponse(1L, "21CS001", "Data Structures", LocalDate.of(2026, 1, 12), PRESENT);
    }

    @Test
    void facultyMarksAttendance201() throws Exception {
        when(service.markAttendance(any())).thenReturn(sample());

        mockMvc.perform(post("/api/attendance").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attendanceId").value(1))
                .andExpect(jsonPath("$.date").value("2026-01-12"))
                .andExpect(jsonPath("$.status").value("PRESENT"));
    }

    @Test
    void lowercaseStatusIsAccepted() throws Exception {
        when(service.markAttendance(any())).thenReturn(sample());

        mockMvc.perform(post("/api/attendance").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("PRESENT", "present")))
                .andExpect(status().isCreated());
    }

    @Test
    void invalidStatusReturns400WithAllowedValues() throws Exception {
        mockMvc.perform(post("/api/attendance").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("PRESENT", "LATE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Invalid value 'LATE' for field 'status'. Allowed values: [PRESENT, ABSENT]"));
        verify(service, never()).markAttendance(any());
    }

    @Test
    void missingMandatoryFieldsReturn400() throws Exception {
        mockMvc.perform(post("/api/attendance").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PRESENT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.studentrollnumber").exists())
                .andExpect(jsonPath("$.validationErrors.subject").exists())
                .andExpect(jsonPath("$.validationErrors.date").exists());
    }

    @Test
    void futureDateReturns400() throws Exception {
        String future = LocalDate.now().plusDays(5).toString();
        mockMvc.perform(post("/api/attendance").with(faculty())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("2026-01-12", future)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.date").value("Attendance cannot be marked for a future date"));
    }

    @Test
    void nonexistentStudentReturns404() throws Exception {
        when(service.markAttendance(any()))
                .thenThrow(new ResourceNotFoundException("Student with roll number 21CS001 not found"));

        mockMvc.perform(post("/api/attendance").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student with roll number 21CS001 not found"));
    }

    @Test
    void duplicateAttendanceReturns409() throws Exception {
        when(service.markAttendance(any())).thenThrow(new DuplicateResourceException("Attendance already marked"));

        mockMvc.perform(post("/api/attendance").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict());
    }

    @Test
    void studentServiceDownReturns503() throws Exception {
        when(service.markAttendance(any()))
                .thenThrow(new ServiceUnavailableException("Student Service is currently unavailable."));

        mockMvc.perform(post("/api/attendance").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void percentageEndpoint() throws Exception {
        when(service.getPercentage("21CS001"))
                .thenReturn(new AttendancePercentageResponse("21CS001", 4, 3, 1, 75.0));

        mockMvc.perform(get("/api/attendance/student/21CS001/percentage").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attendancePercentage").value(75.0))
                .andExpect(jsonPath("$.presentClasses").value(3));
    }

    @Test
    void queryByDate() throws Exception {
        when(service.getByDate(LocalDate.of(2026, 1, 12))).thenReturn(List.of(sample()));

        mockMvc.perform(get("/api/attendance/date/2026-01-12").with(faculty()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subject").value("Data Structures"));
    }

    @Test
    void invalidDateFormatReturns400() throws Exception {
        mockMvc.perform(get("/api/attendance/date/12-01-2026").with(faculty()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void facultyCannotDelete403() throws Exception {
        mockMvc.perform(delete("/api/attendance/1").with(faculty()))
                .andExpect(status().isForbidden());
        verify(service, never()).delete(any());
    }

    @Test
    void adminCanDelete200() throws Exception {
        mockMvc.perform(delete("/api/attendance/1").with(admin()))
                .andExpect(status().isOk());
        verify(service).delete(1L);
    }

    @Test
    void missingTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/attendance"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/attendance")
                        .header("Authorization", "Bearer " + TestJwt.expired(jwtSecret, "FACULTY")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));
    }
}
