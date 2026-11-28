package com.school.attendance.dto;

public record StudentAttendanceStats(
        String studentrollnumber,
        long totalClasses,
        long presentClasses,
        long absentClasses,
        double attendancePercentage
) {
}
