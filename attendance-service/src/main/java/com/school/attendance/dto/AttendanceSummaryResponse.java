package com.school.attendance.dto;

import java.util.List;

/**
 * Complete attendance picture for one student: overall numbers plus a subject-wise breakdown.
 * attendanceStatus is SATISFACTORY when the percentage meets the configured minimum (default 75%),
 * SHORTAGE when it is below, and NO_RECORDS when no class has been recorded yet.
 */
public record AttendanceSummaryResponse(
        String studentrollnumber,
        String studentName,
        long totalClasses,
        long presentClasses,
        long absentClasses,
        double attendancePercentage,
        double minimumRequiredPercentage,
        String attendanceStatus,
        List<SubjectAttendanceStats> subjectWise
) {
}
