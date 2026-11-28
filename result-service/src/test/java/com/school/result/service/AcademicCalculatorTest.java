package com.school.result.service;

import com.school.result.dto.SemesterRecord;
import com.school.result.dto.StudentDto;
import com.school.result.dto.SubjectGrade;
import com.school.result.dto.TranscriptResponse;
import com.school.result.entity.Result;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AcademicCalculatorTest {

    private static final StudentDto STUDENT = new StudentDto(1L, "21CS001", "Ananya Sharma", 4, "CSE");

    private static Result r(String subject, String grade, String year, int sem) {
        return new Result("21CS001", subject, grade, year, sem);
    }

    @Test
    void gradeScaleMapsGradesToPoints() {
        assertThat(GradeScale.points("O")).isEqualTo(10);
        assertThat(GradeScale.points("a+")).isEqualTo(9);
        assertThat(GradeScale.points("P")).isEqualTo(4);
        assertThat(GradeScale.points("F")).isZero();
        assertThat(GradeScale.isPass("F")).isFalse();
        assertThat(GradeScale.isValid("D")).isFalse();
        assertThatThrownBy(() -> GradeScale.points("X")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void classificationBands() {
        assertThat(GradeScale.classify(9.1, false)).isEqualTo("FIRST CLASS WITH DISTINCTION");
        assertThat(GradeScale.classify(7.0, false)).isEqualTo("FIRST CLASS");
        assertThat(GradeScale.classify(6.0, false)).isEqualTo("SECOND CLASS");
        assertThat(GradeScale.classify(4.5, false)).isEqualTo("PASS CLASS");
        assertThat(GradeScale.classify(9.5, true)).isEqualTo("PROMOTED WITH BACKLOGS");
    }

    @Test
    void semestersAreOrderedChronologically() {
        List<SemesterRecord> records = AcademicCalculator.semesterRecords(List.of(
                r("Compilers", "B+", "2025-2026", 5),
                r("Maths", "A", "2024-2025", 1),
                r("Physics", "F", "2024-2025", 1)));

        assertThat(records).extracting(SemesterRecord::semester).containsExactly(1, 5);
        SemesterRecord first = records.get(0);
        assertThat(first.sgpa()).isEqualTo(4.0);       // (8 + 0) / 2
        assertThat(first.subjectsFailed()).isEqualTo(1);
        assertThat(first.subjects()).extracting(SubjectGrade::status).containsExactly("PASS", "FAIL");
    }

    @Test
    void transcriptWithBacklogIsClassifiedAccordingly() {
        TranscriptResponse t = AcademicCalculator.transcript(STUDENT, List.of(
                r("Maths", "A+", "2024-2025", 1),
                r("Physics", "F", "2024-2025", 1),
                r("Chemistry", "B", "2024-2025", 1)));

        assertThat(t.cgpa()).isEqualTo(5.0);
        assertThat(t.subjectsFailed()).isEqualTo(1);
        assertThat(t.classification()).isEqualTo("PROMOTED WITH BACKLOGS");
    }

    @Test
    void emptyTranscript() {
        TranscriptResponse t = AcademicCalculator.transcript(STUDENT, List.of());

        assertThat(t.cgpa()).isZero();
        assertThat(t.semesters()).isEmpty();
        assertThat(t.classification()).isEqualTo("NO RESULTS");
    }

    @Test
    void cgpaIsRoundedToTwoDecimals() {
        assertThat(AcademicCalculator.averagePoints(List.of(
                r("A", "O", "2024-2025", 1), r("B", "A", "2024-2025", 1), r("C", "A", "2024-2025", 1))))
                .isEqualTo(8.67);
    }
}
