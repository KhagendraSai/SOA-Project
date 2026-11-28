package com.school.result.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Student academic transcript: profile, semester-wise grades, SGPA per semester and overall CGPA.
 */
public record TranscriptResponse(
        StudentDto student,
        List<SemesterRecord> semesters,
        int totalSubjects,
        int subjectsPassed,
        int subjectsFailed,
        double cgpa,
        String classification,
        LocalDateTime generatedAt
) {
}
