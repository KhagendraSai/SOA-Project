package com.school.attendance.dto;

import java.util.List;

/**
 * Statistics for one subject across all students.
 *
 * @param totalSessions          number of distinct dates on which the subject was recorded
 * @param studentsBelowMinimum   students whose attendance in this subject is below the minimum percentage
 */
public record SubjectStatisticsResponse(
        String subject,
        long totalRecords,
        long totalSessions,
        long presentCount,
        long absentCount,
        double attendancePercentage,
        long studentsBelowMinimum,
        List<StudentAttendanceStats> studentWise
) {
}
