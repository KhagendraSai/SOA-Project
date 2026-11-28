package com.school.result.dto;

import java.util.List;

/**
 * Results of one semester with its SGPA (average grade points, equal credits).
 */
public record SemesterRecord(
        String academicYear,
        int semester,
        List<SubjectGrade> subjects,
        double sgpa,
        int subjectsPassed,
        int subjectsFailed
) {
}
