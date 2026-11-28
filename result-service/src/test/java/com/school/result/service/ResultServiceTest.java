package com.school.result.service;

import com.school.result.dto.ResultRequest;
import com.school.result.dto.ResultResponse;
import com.school.result.dto.StudentDto;
import com.school.result.dto.TranscriptResponse;
import com.school.result.entity.Result;
import com.school.result.exception.BadRequestException;
import com.school.result.exception.DuplicateResourceException;
import com.school.result.exception.ResourceNotFoundException;
import com.school.result.repository.ResultRepository;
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
class ResultServiceTest {

    private static final StudentDto SECOND_YEAR = new StudentDto(1L, "21CS001", "Ananya Sharma", 2, "CSE");

    @Mock
    private ResultRepository repository;

    @Mock
    private StudentVerificationService studentVerificationService;

    @InjectMocks
    private ResultService service;

    private static Result result(long id, String subject, String grade, String year, int semester) {
        Result r = new Result("21CS001", subject, grade, year, semester);
        r.setResultId(id);
        return r;
    }

    @Test
    void createVerifiesStudentNormalisesAndSaves() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemester(
                "21CS001", "Data Structures", "2025-2026", 3)).thenReturn(false);
        when(repository.save(any(Result.class))).thenAnswer(inv -> {
            Result r = inv.getArgument(0);
            r.setResultId(11L);
            return r;
        });

        ResultResponse response = service.create(
                new ResultRequest("21cs001", " Data  Structures ", " a+ ", "2025-2026", 3));

        assertThat(response.resultId()).isEqualTo(11L);
        assertThat(response.grade()).isEqualTo("A+");
        assertThat(response.subject()).isEqualTo("Data Structures");
        ArgumentCaptor<Result> captor = ArgumentCaptor.forClass(Result.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getStudentrollnumber()).isEqualTo("21CS001");
    }

    @Test
    void duplicateResultIsRejected() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemester(
                "21CS001", "Maths", "2025-2026", 3)).thenReturn(true);

        assertThatThrownBy(() -> service.create(new ResultRequest("21CS001", "Maths", "A", "2025-2026", 3)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already exists");
        verify(repository, never()).save(any());
    }

    @Test
    void unknownStudentIsRejected() {
        when(studentVerificationService.verifyStudentExists("NOPE001"))
                .thenThrow(new ResourceNotFoundException("Student with roll number NOPE001 not found"));

        assertThatThrownBy(() -> service.create(new ResultRequest("NOPE001", "Maths", "A", "2025-2026", 1)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void nonConsecutiveAcademicYearIsRejected() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);

        assertThatThrownBy(() -> service.create(new ResultRequest("21CS001", "Maths", "A", "2025-2027", 1)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("2025-2027");
    }

    @Test
    void semesterBeyondStudentsYearIsRejected() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);

        assertThatThrownBy(() -> service.create(new ResultRequest("21CS001", "Maths", "A", "2025-2026", 5)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("maximum semester 4");
    }

    @Test
    void unknownGradeIsRejected() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);

        assertThatThrownBy(() -> service.create(new ResultRequest("21CS001", "Maths", "Z", "2025-2026", 1)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void invalidSemesterFilterIsRejected() {
        assertThatThrownBy(() -> service.getBySemester(9)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void updateIntoAnExistingSlotIsRejected() {
        when(repository.findById(4L)).thenReturn(Optional.of(result(4, "Maths", "B", "2025-2026", 3)));
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemesterAndResultIdNot(
                "21CS001", "Physics", "2025-2026", 3, 4L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(4L, new ResultRequest("21CS001", "Physics", "A", "2025-2026", 3)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void updateChangesGrade() {
        Result existing = result(4, "Maths", "B", "2025-2026", 3);
        when(repository.findById(4L)).thenReturn(Optional.of(existing));
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);
        when(repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemesterAndResultIdNot(
                "21CS001", "Maths", "2025-2026", 3, 4L)).thenReturn(false);
        when(repository.save(existing)).thenReturn(existing);

        assertThat(service.update(4L, new ResultRequest("21CS001", "Maths", "O", "2025-2026", 3)).grade())
                .isEqualTo("O");
    }

    @Test
    void missingResultThrowsNotFound() {
        when(repository.findById(77L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(77L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Result with ID 77 not found");
    }

    @Test
    void transcriptGroupsBySemesterAndComputesSgpaAndCgpa() {
        when(studentVerificationService.verifyStudentExists("21CS001")).thenReturn(SECOND_YEAR);
        when(repository.findByStudentrollnumberOrderByAcademicYearAscSemesterAscSubjectAsc("21CS001"))
                .thenReturn(List.of(
                        result(1, "Maths", "O", "2024-2025", 1),     // 10
                        result(2, "Physics", "A", "2024-2025", 1),   // 8
                        result(3, "Data Structures", "A+", "2024-2025", 2), // 9
                        result(4, "Digital Logic", "B", "2024-2025", 2)));  // 6

        TranscriptResponse transcript = service.getTranscript("21cs001");

        assertThat(transcript.student().name()).isEqualTo("Ananya Sharma");
        assertThat(transcript.semesters()).hasSize(2);
        assertThat(transcript.semesters().get(0).sgpa()).isEqualTo(9.0);
        assertThat(transcript.semesters().get(1).sgpa()).isEqualTo(7.5);
        assertThat(transcript.cgpa()).isEqualTo(8.25);
        assertThat(transcript.classification()).isEqualTo("FIRST CLASS");
        assertThat(transcript.subjectsFailed()).isZero();
    }
}
