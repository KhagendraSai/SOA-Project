package com.school.result.dto;

import java.util.List;

/** Attendance summary as returned by GET /api/attendance/student/{rollnumber}/summary. */
public record AttendanceSummaryDto(
        String studentrollnumber,
        String studentName,
        long totalClasses,
        long presentClasses,
        long absentClasses,
        double attendancePercentage,
        double minimumRequiredPercentage,
        String attendanceStatus,
        List<SubjectAttendanceDto> subjectWise
) {
}
