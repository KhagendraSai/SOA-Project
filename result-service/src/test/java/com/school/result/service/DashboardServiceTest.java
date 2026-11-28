package com.school.result.service;

import com.school.result.client.AttendanceClient;
import com.school.result.dto.*;
import com.school.result.entity.Result;
import com.school.result.exception.ResourceNotFoundException;
import com.school.result.exception.ServiceUnavailableException;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    private static final Request REQUEST = Request.create(Request.HttpMethod.GET,
            "http://ATTENDANCE-SERVICE/api/attendance/student/21CS001/summary", Collections.emptyMap(), null,
            StandardCharsets.UTF_8, null);
    private static final StudentDto STUDENT = new StudentDto(1L, "21CS001", "Ananya Sharma", 2, "CSE");

    @Mock
    private StudentVerificationService studentVerificationService;

    @Mock
    private AttendanceClient attendanceClient;

    @Mock
    private ResultService resultService;

    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(studentVerificationService, attendanceClient, resultService, 75.0);
    }

    private static Result result(String subject, String grade, String year, int sem) {
        return new Result("21CS001", subject, grade, year, sem);
    }

    private static AttendanceSummaryDto attendance(double overall, SubjectAttendanceDto... subjects) {
        long total = 0;
        long present = 0;
        for (SubjectAttendanceDto s : subjects) {
            total += s.totalClasses();
            present += s.presentClasses();
        }
        return new AttendanceSummaryDto("21CS001", "Ananya Sharma", total, present, total - present, overall, 75.0,
                overall >= 75 ? "SATISFACTORY" : "SHORTAGE", List.of(subjects));
    }

    @Test
    void dashboardCombinesProfileAttendanceAndGrades() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(attendanceClient.getAttendanceSummary("21CS001")).thenReturn(attendance(90.0,
                new SubjectAttendanceDto("Maths", 10, 9, 1, 90.0),
                new SubjectAttendanceDto("Physics", 10, 9, 1, 90.0)));
        when(resultService.findStudentResults("21CS001")).thenReturn(List.of(
                result("Maths", "O", "2024-2025", 1),
                result("Physics", "A+", "2024-2025", 1)));

        StudentDashboardResponse dashboard = dashboardService.getDashboard("21cs001");

        assertThat(dashboard.student().name()).isEqualTo("Ananya Sharma");
        assertThat(dashboard.attendance().attendancePercentage()).isEqualTo(90.0);
        assertThat(dashboard.academicRecords()).hasSize(1);
        assertThat(dashboard.subjectPerformance()).hasSize(2);
        SubjectPerformance maths = dashboard.subjectPerformance().get(0);
        assertThat(maths.subject()).isEqualTo("Maths");
        assertThat(maths.grade()).isEqualTo("O");
        assertThat(maths.attendancePercentage()).isEqualTo(90.0);
        assertThat(dashboard.performanceSummary().cgpa()).isEqualTo(9.5);
        assertThat(dashboard.performanceSummary().overallRating()).isEqualTo("EXCELLENT");
        assertThat(dashboard.performanceSummary().topSubjects()).containsExactly("Maths");
        assertThat(dashboard.warnings()).isEmpty();
    }

    @Test
    void dashboardDegradesGracefullyWhenAttendanceServiceIsDown() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(attendanceClient.getAttendanceSummary("21CS001")).thenThrow(new FeignException.ServiceUnavailable(
                "Load balancer does not contain an instance for the service ATTENDANCE-SERVICE", REQUEST, null, null));
        when(resultService.findStudentResults("21CS001")).thenReturn(List.of(result("Maths", "B", "2024-2025", 1)));

        StudentDashboardResponse dashboard = dashboardService.getDashboard("21CS001");

        assertThat(dashboard.attendance()).isNull();
        assertThat(dashboard.warnings()).containsExactly(DashboardService.ATTENDANCE_UNAVAILABLE);
        assertThat(dashboard.subjectPerformance().get(0).attendancePercentage()).isNull();
        assertThat(dashboard.performanceSummary().attendanceStatus()).isEqualTo("UNAVAILABLE");
        assertThat(dashboard.performanceSummary().cgpa()).isEqualTo(6.0);
        assertThat(dashboard.performanceSummary().overallRating()).isEqualTo("AVERAGE");
    }

    @Test
    void backlogAndAttendanceShortageMarkStudentAtRisk() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(attendanceClient.getAttendanceSummary("21CS001")).thenReturn(attendance(60.0,
                new SubjectAttendanceDto("Maths", 10, 6, 4, 60.0)));
        when(resultService.findStudentResults("21CS001")).thenReturn(List.of(
                result("Maths", "F", "2024-2025", 1),
                result("Chemistry", "A", "2024-2025", 1)));

        PerformanceSummary summary = dashboardService.getDashboard("21CS001").performanceSummary();

        assertThat(summary.overallRating()).isEqualTo("AT_RISK");
        assertThat(summary.subjectsFailed()).isEqualTo(1);
        assertThat(summary.backlogSubjects()).containsExactly("Maths (2024-2025, semester 1)");
        assertThat(summary.academicStanding()).isEqualTo("PROMOTED WITH BACKLOGS");
        assertThat(summary.remarks()).anyMatch(r -> r.contains("below the required"));
    }

    @Test
    void subjectsOnlyInAttendanceAppearWithoutGrade() {
        List<SubjectPerformance> merged = dashboardService.mergeSubjects(
                attendance(80.0, new SubjectAttendanceDto("Networks", 5, 4, 1, 80.0)), List.of());

        assertThat(merged).hasSize(1);
        assertThat(merged.get(0).grade()).isNull();
        assertThat(merged.get(0).remark()).isEqualTo("Result not yet published");
    }

    @Test
    void unknownStudentFailsWith404AndSkipsOtherCalls() {
        when(studentVerificationService.verifyStudentExists("NOPE001"))
                .thenThrow(new ResourceNotFoundException("Student with roll number NOPE001 not found"));

        assertThatThrownBy(() -> dashboardService.getDashboard("NOPE001"))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(attendanceClient, never()).getAttendanceSummary(any());
        verify(resultService, never()).findStudentResults(any());
    }

    @Test
    void attendanceEndpointReports503WhenAttendanceServiceIsDown() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(attendanceClient.getAttendanceSummary("21CS001"))
                .thenThrow(new FeignException.InternalServerError("boom", REQUEST, null, null));

        assertThatThrownBy(() -> dashboardService.getAttendanceSummary("21CS001"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void noDataGivesInsufficientDataRating() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(attendanceClient.getAttendanceSummary("21CS001")).thenReturn(
                new AttendanceSummaryDto("21CS001", "Ananya Sharma", 0, 0, 0, 0.0, 75.0, "NO_RECORDS", List.of()));
        when(resultService.findStudentResults("21CS001")).thenReturn(List.of());

        StudentDashboardResponse dashboard = dashboardService.getDashboard("21CS001");

        assertThat(dashboard.performanceSummary().overallRating()).isEqualTo("INSUFFICIENT_DATA");
        assertThat(dashboard.warnings()).anyMatch(w -> w.contains("No academic results"));
    }
}
