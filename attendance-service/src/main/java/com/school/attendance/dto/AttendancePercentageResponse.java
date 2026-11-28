package com.school.attendance.dto;

/**
 * Attendance Percentage = (Number of Present Classes / Total Classes) x 100, rounded to 2 decimals.
 */
public record AttendancePercentageResponse(
        String studentrollnumber,
        long totalClasses,
        long presentClasses,
        long absentClasses,
        double attendancePercentage
) {
}
