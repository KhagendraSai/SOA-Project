package com.school.result.dto;

/**
 * One subject on the dashboard: attendance and latest grade side by side.
 * Attendance fields are null when the Attendance Service could not be reached;
 * grade fields are null when no result has been published for the subject yet.
 */
public record SubjectPerformance(
        String subject,
        Long totalClasses,
        Long presentClasses,
        Long absentClasses,
        Double attendancePercentage,
        String grade,
        Integer gradePoints,
        String academicYear,
        Integer semester,
        String remark
) {
}
