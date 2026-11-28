package com.school.result.repository;

import com.school.result.entity.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class ResultRepositoryTest {

    @Autowired
    private ResultRepository repository;

    @BeforeEach
    void seed() {
        repository.saveAndFlush(new Result("21CS001", "Physics", "A", "2024-2025", 1));
        repository.saveAndFlush(new Result("21CS001", "Maths", "O", "2024-2025", 1));
        repository.saveAndFlush(new Result("21CS001", "Data Structures", "B+", "2025-2026", 3));
        repository.saveAndFlush(new Result("21CS002", "Maths", "B", "2024-2025", 1));
    }

    @Test
    void studentResultsAreOrderedByYearSemesterAndSubject() {
        assertThat(repository.findByStudentrollnumberOrderByAcademicYearAscSemesterAscSubjectAsc("21CS001"))
                .extracting(Result::getSubject)
                .containsExactly("Maths", "Physics", "Data Structures");
    }

    @Test
    void filtersBySubjectYearAndSemester() {
        assertThat(repository.findBySubjectIgnoreCaseOrderByAcademicYearAscSemesterAscStudentrollnumberAsc("MATHS"))
                .hasSize(2);
        assertThat(repository.findByAcademicYearOrderBySemesterAscStudentrollnumberAsc("2025-2026")).hasSize(1);
        assertThat(repository.findBySemesterOrderByAcademicYearAscStudentrollnumberAsc(1)).hasSize(3);
    }

    @Test
    void duplicateDetection() {
        assertThat(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemester(
                "21CS001", "maths", "2024-2025", 1)).isTrue();
        assertThat(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemester(
                "21CS001", "maths", "2025-2026", 1)).isFalse();
    }

    @Test
    void databaseUniqueConstraintPreventsDuplicateResult() {
        assertThatThrownBy(() -> repository.saveAndFlush(new Result("21CS001", "Maths", "A", "2024-2025", 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
