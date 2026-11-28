package com.school.result.dto;

/** Subject-wise attendance as returned by the Attendance Service. */
public record SubjectAttendanceDto(
        String subject,
        long totalClasses,
        long presentClasses,
        long absentClasses,
        double attendancePercentage
) {
}
