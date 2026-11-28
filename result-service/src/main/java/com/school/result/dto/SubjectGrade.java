package com.school.result.dto;

/**
 * One subject on a transcript. status is PASS or FAIL (grade F).
 */
public record SubjectGrade(
        Long resultId,
        String subject,
        String grade,
        int gradePoints,
        String status
) {
}
