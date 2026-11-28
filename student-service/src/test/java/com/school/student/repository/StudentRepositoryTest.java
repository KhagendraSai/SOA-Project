package com.school.student.repository;

import com.school.student.entity.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class StudentRepositoryTest {

    @Autowired
    private StudentRepository repository;

    @BeforeEach
    void seed() {
        repository.saveAndFlush(new Student("21CS001", "Ananya Sharma", 2, "Computer Science"));
        repository.saveAndFlush(new Student("21EC014", "Rahul Verma", 3, "Electronics"));
    }

    @Test
    void findsStudentByRollNumber() {
        assertThat(repository.findByRollnumber("21CS001"))
                .isPresent()
                .get()
                .extracting(Student::getName)
                .isEqualTo("Ananya Sharma");
        assertThat(repository.findByRollnumber("UNKNOWN")).isEmpty();
    }

    @Test
    void existsByRollNumber() {
        assertThat(repository.existsByRollnumber("21EC014")).isTrue();
        assertThat(repository.existsByRollnumber("99XX999")).isFalse();
    }

    @Test
    void databaseRejectsDuplicateRollNumber() {
        assertThatThrownBy(() -> repository.saveAndFlush(new Student("21CS001", "Duplicate", 1, "CSE")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void filtersByBranchAndYear() {
        assertThat(repository.findByBranchIgnoreCase("electronics")).hasSize(1);
        assertThat(repository.findByYearOfStudy(2)).extracting(Student::getRollnumber).containsExactly("21CS001");
        assertThat(repository.findByNameContainingIgnoreCase("rahul")).hasSize(1);
    }
}
