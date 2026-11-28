package com.school.attendance.dto;

public record SubjectAttendanceStats(
        String subject,
        long totalClasses,
        long presentClasses,
        long absentClasses,
        double attendancePercentage
) {
}
