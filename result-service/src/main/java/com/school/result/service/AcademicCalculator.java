package com.school.result.service;

import com.school.result.dto.SemesterRecord;
import com.school.result.dto.StudentDto;
import com.school.result.dto.SubjectGrade;
import com.school.result.dto.TranscriptResponse;
import com.school.result.entity.Result;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Pure calculation helpers for transcripts: grouping by semester, SGPA and CGPA.
 */
public final class AcademicCalculator {

    private static final Comparator<Result> CHRONOLOGICAL = Comparator
            .comparing(Result::getAcademicYear)
            .thenComparing(Result::getSemester)
            .thenComparing(r -> r.getSubject().toLowerCase(Locale.ROOT));

    private AcademicCalculator() {
    }

    public static List<SemesterRecord> semesterRecords(List<Result> results) {
        Map<String, List<Result>> bySemester = results.stream()
                .sorted(CHRONOLOGICAL)
                .collect(Collectors.groupingBy(r -> r.getAcademicYear() + "#" + r.getSemester(),
                        LinkedHashMap::new, Collectors.toList()));

        return bySemester.values().stream()
                .map(AcademicCalculator::toSemesterRecord)
                .toList();
    }

    private static SemesterRecord toSemesterRecord(List<Result> semesterResults) {
        List<SubjectGrade> subjects = semesterResults.stream()
                .map(r -> new SubjectGrade(r.getResultId(), r.getSubject(), r.getGrade(),
                        GradeScale.points(r.getGrade()), GradeScale.isPass(r.getGrade()) ? "PASS" : "FAIL"))
                .toList();
        int failed = (int) subjects.stream().filter(s -> "FAIL".equals(s.status())).count();
        Result first = semesterResults.get(0);
        return new SemesterRecord(first.getAcademicYear(), first.getSemester(), subjects,
                averagePoints(semesterResults), subjects.size() - failed, failed);
    }

    /** Average grade points rounded to 2 decimals (0 when there are no results). */
    public static double averagePoints(List<Result> results) {
        if (results.isEmpty()) {
            return 0.0;
        }
        double average = results.stream().mapToInt(r -> GradeScale.points(r.getGrade())).average().orElse(0.0);
        return GradeScale.round2(average);
    }

    public static TranscriptResponse transcript(StudentDto student, List<Result> results) {
        List<SemesterRecord> semesters = semesterRecords(results);
        int failed = (int) results.stream().filter(r -> !GradeScale.isPass(r.getGrade())).count();
        double cgpa = averagePoints(results);
        String classification = results.isEmpty() ? "NO RESULTS" : GradeScale.classify(cgpa, failed > 0);
        return new TranscriptResponse(student, semesters, results.size(), results.size() - failed, failed,
                cgpa, classification, LocalDateTime.now());
    }
}
