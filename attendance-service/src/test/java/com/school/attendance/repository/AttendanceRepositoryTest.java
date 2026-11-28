package com.school.attendance.repository;

import com.school.attendance.entity.Attendance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;

import static com.school.attendance.entity.AttendanceStatus.ABSENT;
import static com.school.attendance.entity.AttendanceStatus.PRESENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class AttendanceRepositoryTest {

    private static final LocalDate DAY1 = LocalDate.of(2026, 2, 2);
    private static final LocalDate DAY2 = LocalDate.of(2026, 2, 3);

    @Autowired
    private AttendanceRepository repository;

    private Attendance first;

    @BeforeEach
    void seed() {
        first = repository.saveAndFlush(new Attendance("21CS001", "Maths", DAY2, PRESENT));
        repository.saveAndFlush(new Attendance("21CS001", "Maths", DAY1, ABSENT));
        repository.saveAndFlush(new Attendance("21CS002", "Physics", DAY1, PRESENT));
    }

    @Test
    void findsByRollNumberOrderedByDate() {
        assertThat(repository.findByStudentrollnumberOrderByDateAsc("21CS001"))
                .extracting(Attendance::getDate)
                .containsExactly(DAY1, DAY2);
    }

    @Test
    void findsBySubjectIgnoringCaseAndByDate() {
        assertThat(repository.findBySubjectIgnoreCaseOrderByDateAsc("maths")).hasSize(2);
        assertThat(repository.findByDateOrderByStudentrollnumberAsc(DAY1))
                .extracting(Attendance::getStudentrollnumber)
                .containsExactly("21CS001", "21CS002");
    }

    @Test
    void duplicateDetectionQueries() {
        assertThat(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDate("21CS001", "MATHS", DAY2))
                .isTrue();
        assertThat(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDate("21CS001", "Physics", DAY2))
                .isFalse();
        // the record itself is excluded when updating
        assertThat(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDateAndAttendanceIdNot(
                "21CS001", "Maths", DAY2, first.getAttendanceId())).isFalse();
    }

    @Test
    void databaseUniqueConstraintPreventsDuplicateAttendance() {
        assertThatThrownBy(() -> repository.saveAndFlush(new Attendance("21CS001", "Maths", DAY2, ABSENT)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
