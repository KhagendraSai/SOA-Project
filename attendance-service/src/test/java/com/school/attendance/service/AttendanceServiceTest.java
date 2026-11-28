package com.school.attendance.service;

import com.school.attendance.dto.*;
import com.school.attendance.entity.Attendance;
import com.school.attendance.entity.AttendanceStatus;
import com.school.attendance.exception.DuplicateResourceException;
import com.school.attendance.exception.ResourceNotFoundException;
import com.school.attendance.exception.ServiceUnavailableException;
import com.school.attendance.repository.AttendanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.school.attendance.entity.AttendanceStatus.ABSENT;
import static com.school.attendance.entity.AttendanceStatus.PRESENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    private static final LocalDate DAY1 = LocalDate.of(2026, 1, 12);
    private static final LocalDate DAY2 = LocalDate.of(2026, 1, 13);
    private static final StudentDto STUDENT = new StudentDto(1L, "21CS001", "Ananya Sharma", 2, "CSE");

    @Mock
    private AttendanceRepository repository;

    @Mock
    private StudentVerificationService studentVerificationService;

    private AttendanceService service;

    @BeforeEach
    void setUp() {
        service = new AttendanceService(repository, studentVerificationService, 75.0);
    }

    private static Attendance record(long id, String roll, String subject, LocalDate date, AttendanceStatus status) {
        Attendance a = new Attendance(roll, subject, date, status);
        a.setAttendanceId(id);
        return a;
    }

    // ---------------------------------------------------------------- creation & validation

    @Test
    void markAttendanceVerifiesStudentAndSaves() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDate("21CS001", "Data Structures", DAY1))
                .thenReturn(false);
        when(repository.save(any(Attendance.class))).thenAnswer(inv -> {
            Attendance a = inv.getArgument(0);
            a.setAttendanceId(7L);
            return a;
        });

        AttendanceResponse response = service.markAttendance(
                new AttendanceRequest(" 21cs001 ", "  Data   Structures ", DAY1, PRESENT));

        assertThat(response.attendanceId()).isEqualTo(7L);
        assertThat(response.studentrollnumber()).isEqualTo("21CS001");
        assertThat(response.subject()).isEqualTo("Data Structures");
        assertThat(response.status()).isEqualTo(PRESENT);
        verify(studentVerificationService).verifyStudentExists("21CS001");
    }

    @Test
    void markAttendanceForUnknownStudentIsRejected() {
        when(studentVerificationService.verifyStudentExists("99XX999"))
                .thenThrow(new ResourceNotFoundException("Student with roll number 99XX999 not found"));

        assertThatThrownBy(() -> service.markAttendance(new AttendanceRequest("99XX999", "Maths", DAY1, PRESENT)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99XX999");
        verify(repository, never()).save(any());
    }

    @Test
    void duplicateAttendanceIsRejected() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDate("21CS001", "Maths", DAY1))
                .thenReturn(true);

        assertThatThrownBy(() -> service.markAttendance(new AttendanceRequest("21CS001", "Maths", DAY1, ABSENT)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already marked");
        verify(repository, never()).save(any());
    }

    @Test
    void studentServiceOutagePropagatesAsServiceUnavailable() {
        when(studentVerificationService.verifyStudentExists("21CS001"))
                .thenThrow(new ServiceUnavailableException("Student Service is currently unavailable"));

        assertThatThrownBy(() -> service.markAttendance(new AttendanceRequest("21CS001", "Maths", DAY1, PRESENT)))
                .isInstanceOf(ServiceUnavailableException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void updateToAnExistingSlotIsRejected() {
        when(repository.findById(3L)).thenReturn(Optional.of(record(3, "21CS001", "Maths", DAY1, PRESENT)));
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDateAndAttendanceIdNot(
                "21CS001", "Maths", DAY2, 3L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(3L, new AttendanceRequest("21CS001", "Maths", DAY2, ABSENT)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(studentVerificationService, never()).verifyStudentExists(any());
    }

    @Test
    void updateChangesStatus() {
        Attendance existing = record(3, "21CS001", "Maths", DAY1, PRESENT);
        when(repository.findById(3L)).thenReturn(Optional.of(existing));
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDateAndAttendanceIdNot(
                "21CS001", "Maths", DAY1, 3L)).thenReturn(false);
        when(repository.save(existing)).thenReturn(existing);

        AttendanceResponse updated = service.update(3L, new AttendanceRequest("21CS001", "Maths", DAY1, ABSENT));

        assertThat(updated.status()).isEqualTo(ABSENT);
    }

    @Test
    void unknownAttendanceIdThrowsNotFound() {
        when(repository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(404L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Attendance record with ID 404 not found");
    }

    // ---------------------------------------------------------------- percentage & statistics

    @Test
    void percentageFormula() {
        assertThat(AttendanceService.calculatePercentage(3, 4)).isEqualTo(75.0);
        assertThat(AttendanceService.calculatePercentage(2, 3)).isEqualTo(66.67);
        assertThat(AttendanceService.calculatePercentage(1, 3)).isEqualTo(33.33);
        assertThat(AttendanceService.calculatePercentage(5, 5)).isEqualTo(100.0);
        assertThat(AttendanceService.calculatePercentage(0, 0)).isEqualTo(0.0);
    }

    @Test
    void studentPercentageIsPresentOverTotalTimesHundred() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(repository.findByStudentrollnumberOrderByDateAsc("21CS001")).thenReturn(List.of(
                record(1, "21CS001", "Maths", DAY1, PRESENT),
                record(2, "21CS001", "Maths", DAY2, PRESENT),
                record(3, "21CS001", "Physics", DAY1, PRESENT),
                record(4, "21CS001", "Physics", DAY2, ABSENT)));

        AttendancePercentageResponse response = service.getPercentage("21cs001");

        assertThat(response.totalClasses()).isEqualTo(4);
        assertThat(response.presentClasses()).isEqualTo(3);
        assertThat(response.absentClasses()).isEqualTo(1);
        assertThat(response.attendancePercentage()).isEqualTo(75.0);
    }

    @Test
    void percentageWithNoClassesIsZero() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(repository.findByStudentrollnumberOrderByDateAsc("21CS001")).thenReturn(List.of());

        assertThat(service.getPercentage("21CS001").attendancePercentage()).isEqualTo(0.0);
    }

    @Test
    void percentageForUnknownStudentThrowsNotFound() {
        when(studentVerificationService.verifyStudentExists("NOPE001"))
                .thenThrow(new ResourceNotFoundException("Student with roll number NOPE001 not found"));

        assertThatThrownBy(() -> service.getPercentage("NOPE001")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void summaryFlagsShortageAndGroupsSubjectsCaseInsensitively() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(STUDENT);
        when(repository.findByStudentrollnumberOrderByDateAsc("21CS001")).thenReturn(List.of(
                record(1, "21CS001", "Maths", DAY1, PRESENT),
                record(2, "21CS001", "maths", DAY2, ABSENT),
                record(3, "21CS001", "Physics", DAY1, ABSENT)));

        AttendanceSummaryResponse summary = service.getSummary("21CS001");

        assertThat(summary.studentName()).isEqualTo("Ananya Sharma");
        assertThat(summary.attendancePercentage()).isEqualTo(33.33);
        assertThat(summary.attendanceStatus()).isEqualTo("SHORTAGE");
        assertThat(summary.subjectWise()).hasSize(2);
        SubjectAttendanceStats maths = summary.subjectWise().get(0);
        assertThat(maths.subject()).isEqualTo("Maths");
        assertThat(maths.totalClasses()).isEqualTo(2);
        assertThat(maths.attendancePercentage()).isEqualTo(50.0);
        assertThat(summary.subjectWise().get(1).attendancePercentage()).isEqualTo(0.0);
    }

    @Test
    void subjectStatisticsCountSessionsAndStudentsBelowMinimum() {
        when(repository.findBySubjectIgnoreCaseOrderByDateAsc("Maths")).thenReturn(List.of(
                record(1, "21CS001", "Maths", DAY1, PRESENT),
                record(2, "21CS002", "Maths", DAY1, ABSENT),
                record(3, "21CS001", "Maths", DAY2, PRESENT),
                record(4, "21CS002", "Maths", DAY2, PRESENT)));

        SubjectStatisticsResponse stats = service.getSubjectStatistics("Maths");

        assertThat(stats.totalRecords()).isEqualTo(4);
        assertThat(stats.totalSessions()).isEqualTo(2);
        assertThat(stats.presentCount()).isEqualTo(3);
        assertThat(stats.attendancePercentage()).isEqualTo(75.0);
        assertThat(stats.studentsBelowMinimum()).isEqualTo(1);
        assertThat(stats.studentWise()).extracting(StudentAttendanceStats::studentrollnumber)
                .containsExactly("21CS001", "21CS002");
    }

    @Test
    void subjectStatisticsForUnknownSubjectThrowsNotFound() {
        when(repository.findBySubjectIgnoreCaseOrderByDateAsc("Astrology")).thenReturn(List.of());

        assertThatThrownBy(() -> service.getSubjectStatistics("Astrology"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
