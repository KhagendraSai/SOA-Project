package com.school.result.dto;

import java.util.List;

/**
 * Overall academic performance summary.
 * overallRating: EXCELLENT, GOOD, AVERAGE, AT_RISK or INSUFFICIENT_DATA.
 */
public record PerformanceSummary(
        Double cgpa,
        String academicStanding,
        Double attendancePercentage,
        String attendanceStatus,
        int totalSubjectsGraded,
        int subjectsPassed,
        int subjectsFailed,
        List<String> backlogSubjects,
        List<String> topSubjects,
        String overallRating,
        List<String> remarks
) {
}
