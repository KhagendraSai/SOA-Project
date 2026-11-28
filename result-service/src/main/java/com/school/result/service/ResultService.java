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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class ResultService {

    private static final Logger log = LoggerFactory.getLogger(ResultService.class);
    private static final int SEMESTERS_PER_YEAR = 2;

    private final ResultRepository repository;
    private final StudentVerificationService studentVerificationService;

    public ResultService(ResultRepository repository, StudentVerificationService studentVerificationService) {
        this.repository = repository;
        this.studentVerificationService = studentVerificationService;
    }

    // ------------------------------------------------------------------ normalisation & validation

    public static String normalizeRollnumber(String rollnumber) {
        return rollnumber == null ? null : rollnumber.trim().toUpperCase(Locale.ROOT);
    }

    public static String normalizeSubject(String subject) {
        return subject == null ? null : subject.trim().replaceAll("\\s+", " ");
    }

    /** Academic year must be "YYYY-YYYY" where the second year is the first year + 1. */
    static void validateAcademicYear(String academicYear) {
        if (academicYear == null || !academicYear.matches("\\d{4}-\\d{4}")) {
            throw new BadRequestException("Academic year must be in the format YYYY-YYYY, e.g. 2025-2026");
        }
        int start = Integer.parseInt(academicYear.substring(0, 4));
        int end = Integer.parseInt(academicYear.substring(5));
        if (end != start + 1) {
            throw new BadRequestException("Academic year " + academicYear
                    + " is invalid: the second year must follow the first (e.g. 2025-2026)");
        }
    }

    static void validateSemester(Integer semester) {
        if (semester == null || semester < 1 || semester > 8) {
            throw new BadRequestException("Semester must be between 1 and 8");
        }
    }

    /** A student in year N can only have results up to semester 2N. */
    static void validateSemesterForStudent(Integer semester, StudentDto student) {
        if (student.yearOfStudy() != null && semester > student.yearOfStudy() * SEMESTERS_PER_YEAR) {
            throw new BadRequestException("Semester " + semester + " is not valid for student "
                    + student.rollnumber() + " who is in year " + student.yearOfStudy()
                    + " (maximum semester " + student.yearOfStudy() * SEMESTERS_PER_YEAR + ")");
        }
    }

    private Result validated(ResultRequest request, StudentDto student) {
        String grade = GradeScale.normalize(request.grade());
        if (!GradeScale.isValid(grade)) {
            throw new BadRequestException("Grade must be one of " + String.join(", ", GradeScale.allowedGrades()));
        }
        validateAcademicYear(request.academicYear());
        validateSemester(request.semester());
        validateSemesterForStudent(request.semester(), student);
        return new Result(student.rollnumber(), normalizeSubject(request.subject()), grade,
                request.academicYear(), request.semester());
    }

    // ------------------------------------------------------------------ CRUD

    @Transactional
    public ResultResponse create(ResultRequest request) {
        String rollnumber = normalizeRollnumber(request.studentrollnumber());
        StudentDto student = studentVerificationService.verifyStudentExists(rollnumber);
        Result candidate = validated(request, student);

        if (repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemester(
                candidate.getStudentrollnumber(), candidate.getSubject(),
                candidate.getAcademicYear(), candidate.getSemester())) {
            throw new DuplicateResourceException("Result already exists for student " + candidate.getStudentrollnumber()
                    + " in " + candidate.getSubject() + " for " + candidate.getAcademicYear()
                    + " semester " + candidate.getSemester());
        }

        Result saved = repository.save(candidate);
        log.info("Added result id={} {} {} {} sem {} -> {}", saved.getResultId(), saved.getStudentrollnumber(),
                saved.getSubject(), saved.getAcademicYear(), saved.getSemester(), saved.getGrade());
        return ResultResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<ResultResponse> getAll() {
        return repository.findAll().stream().map(ResultResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ResultResponse get(Long id) {
        return ResultResponse.from(findById(id));
    }

    @Transactional(readOnly = true)
    public List<ResultResponse> getByStudent(String rollnumber) {
        return findStudentResults(normalizeRollnumber(rollnumber)).stream().map(ResultResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ResultResponse> getBySubject(String subject) {
        return repository.findBySubjectIgnoreCaseOrderByAcademicYearAscSemesterAscStudentrollnumberAsc(
                normalizeSubject(subject)).stream().map(ResultResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ResultResponse> getByAcademicYear(String academicYear) {
        validateAcademicYear(academicYear);
        return repository.findByAcademicYearOrderBySemesterAscStudentrollnumberAsc(academicYear).stream()
                .map(ResultResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ResultResponse> getBySemester(Integer semester) {
        validateSemester(semester);
        return repository.findBySemesterOrderByAcademicYearAscStudentrollnumberAsc(semester).stream()
                .map(ResultResponse::from).toList();
    }

    @Transactional
    public ResultResponse update(Long id, ResultRequest request) {
        Result existing = findById(id);
        StudentDto student = studentVerificationService.verifyStudentExists(
                normalizeRollnumber(request.studentrollnumber()));
        Result candidate = validated(request, student);

        if (repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemesterAndResultIdNot(
                candidate.getStudentrollnumber(), candidate.getSubject(),
                candidate.getAcademicYear(), candidate.getSemester(), id)) {
            throw new DuplicateResourceException("Another result already exists for student "
                    + candidate.getStudentrollnumber() + " in " + candidate.getSubject() + " for "
                    + candidate.getAcademicYear() + " semester " + candidate.getSemester());
        }

        existing.setStudentrollnumber(candidate.getStudentrollnumber());
        existing.setSubject(candidate.getSubject());
        existing.setGrade(candidate.getGrade());
        existing.setAcademicYear(candidate.getAcademicYear());
        existing.setSemester(candidate.getSemester());
        Result saved = repository.save(existing);
        log.info("Updated result id={} -> {} {} {}", id, saved.getSubject(), saved.getAcademicYear(), saved.getGrade());
        return ResultResponse.from(saved);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findById(id));
        log.info("Deleted result id={}", id);
    }

    // ------------------------------------------------------------------ transcript

    @Transactional(readOnly = true)
    public TranscriptResponse getTranscript(String rollnumber) {
        String normalized = normalizeRollnumber(rollnumber);
        StudentDto student = studentVerificationService.verifyStudentExists(normalized);
        return AcademicCalculator.transcript(student, findStudentResults(normalized));
    }

    /** Used by the dashboard. */
    @Transactional(readOnly = true)
    public List<Result> findStudentResults(String normalizedRollnumber) {
        return repository.findByStudentrollnumberOrderByAcademicYearAscSemesterAscSubjectAsc(normalizedRollnumber);
    }

    private Result findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Result with ID " + id + " not found"));
    }
}
