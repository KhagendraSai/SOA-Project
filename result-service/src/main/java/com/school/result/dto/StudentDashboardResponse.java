package com.school.result.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Student Academic Performance Dashboard - combines data from the Student, Attendance and Result services.
 * No business data is duplicated: everything is read live from the owning service.
 *
 * @param attendance null when the Attendance Service is unavailable (see warnings)
 * @param warnings   non-fatal problems, e.g. a dependent service that could not be reached
 */
public record StudentDashboardResponse(
        StudentDto student,
        AttendanceSummaryDto attendance,
        List<SemesterRecord> academicRecords,
        List<SubjectPerformance> subjectPerformance,
        PerformanceSummary performanceSummary,
        List<String> warnings,
        LocalDateTime generatedAt
) {
}
