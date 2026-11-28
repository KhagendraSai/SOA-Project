package com.school.student.service;

import com.school.student.dto.StudentRequest;
import com.school.student.dto.StudentResponse;
import com.school.student.entity.Student;
import com.school.student.exception.BadRequestException;
import com.school.student.exception.DuplicateResourceException;
import com.school.student.exception.ResourceNotFoundException;
import com.school.student.repository.StudentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

    @Mock
    private StudentRepository repository;

    @InjectMocks
    private StudentService service;

    private static Student student(Long id, String roll) {
        Student s = new Student(roll, "Ananya Sharma", 2, "Computer Science");
        s.setStudentId(id);
        return s;
    }

    @Test
    void createStudentNormalisesRollNumberAndSaves() {
        when(repository.existsByRollnumber("21CS001")).thenReturn(false);
        when(repository.save(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setStudentId(10L);
            return s;
        });

        StudentResponse response = service.createStudent(
                new StudentRequest(" 21cs001 ", " Ananya Sharma ", 2, "Computer Science"));

        assertThat(response.studentId()).isEqualTo(10L);
        assertThat(response.rollnumber()).isEqualTo("21CS001");
        assertThat(response.name()).isEqualTo("Ananya Sharma");
        ArgumentCaptor<Student> captor = ArgumentCaptor.forClass(Student.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getYearOfStudy()).isEqualTo(2);
    }

    @Test
    void createStudentWithDuplicateRollNumberThrowsConflict() {
        when(repository.existsByRollnumber("21CS001")).thenReturn(true);

        assertThatThrownBy(() -> service.createStudent(
                new StudentRequest("21CS001", "Another Student", 1, "ECE")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("21CS001");
        verify(repository, never()).save(any());
    }

    @Test
    void getStudentByIdReturnsStudent() {
        when(repository.findById(1L)).thenReturn(Optional.of(student(1L, "21CS001")));

        assertThat(service.getStudent(1L).rollnumber()).isEqualTo("21CS001");
    }

    @Test
    void getMissingStudentThrowsNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStudent(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Student with ID 99 not found");
    }

    @Test
    void getByRollNumberIsCaseInsensitive() {
        when(repository.findByRollnumber("21CS001")).thenReturn(Optional.of(student(1L, "21CS001")));

        assertThat(service.getStudentByRollnumber("21cs001").studentId()).isEqualTo(1L);
    }

    @Test
    void getByUnknownRollNumberThrowsNotFound() {
        when(repository.findByRollnumber("NOPE404")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStudentByRollnumber("nope404"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("NOPE404");
    }

    @Test
    void getAllStudentsMapsToDtos() {
        when(repository.findAll()).thenReturn(List.of(student(1L, "21CS001"), student(2L, "21CS002")));

        assertThat(service.getAllStudents()).extracting(StudentResponse::rollnumber)
                .containsExactly("21CS001", "21CS002");
    }

    @Test
    void updateStudentChangesAllFields() {
        Student existing = student(1L, "21CS001");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        StudentResponse updated = service.updateStudent(1L,
                new StudentRequest("21CS001", "Ananya S", 3, "Information Technology"));

        assertThat(updated.name()).isEqualTo("Ananya S");
        assertThat(updated.yearOfStudy()).isEqualTo(3);
        assertThat(updated.branch()).isEqualTo("Information Technology");
        verify(repository, never()).existsByRollnumber(any());
    }

    @Test
    void updateToRollNumberOwnedByAnotherStudentThrowsConflict() {
        when(repository.findById(1L)).thenReturn(Optional.of(student(1L, "21CS001")));
        when(repository.existsByRollnumber("21CS002")).thenReturn(true);

        assertThatThrownBy(() -> service.updateStudent(1L,
                new StudentRequest("21CS002", "Ananya Sharma", 2, "Computer Science")))
                .isInstanceOf(DuplicateResourceException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void deleteStudentRemovesEntity() {
        Student existing = student(1L, "21CS001");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        service.deleteStudent(1L);

        verify(repository).delete(existing);
    }

    @Test
    void deleteMissingStudentThrowsNotFound() {
        when(repository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteStudent(5L)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).delete(any());
    }

    @Test
    void invalidYearFilterIsRejected() {
        assertThatThrownBy(() -> service.getByYearOfStudy(5)).isInstanceOf(BadRequestException.class);
    }
}
