package com.school.student.service;

import com.school.student.dto.StudentRequest;
import com.school.student.dto.StudentResponse;
import com.school.student.entity.Student;
import com.school.student.exception.BadRequestException;
import com.school.student.exception.DuplicateResourceException;
import com.school.student.exception.ResourceNotFoundException;
import com.school.student.repository.StudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class StudentService {

    private static final Logger log = LoggerFactory.getLogger(StudentService.class);

    private final StudentRepository repository;

    public StudentService(StudentRepository repository) {
        this.repository = repository;
    }

    /** Roll numbers are stored trimmed and upper-cased so "21cs001" and "21CS001" are the same student. */
    public static String normalizeRollnumber(String rollnumber) {
        return rollnumber == null ? null : rollnumber.trim().toUpperCase(Locale.ROOT);
    }

    @Transactional
    public StudentResponse createStudent(StudentRequest request) {
        String rollnumber = normalizeRollnumber(request.rollnumber());
        if (repository.existsByRollnumber(rollnumber)) {
            throw new DuplicateResourceException("Student with roll number " + rollnumber + " already exists");
        }
        Student saved = repository.save(new Student(
                rollnumber, request.name().trim(), request.yearOfStudy(), request.branch().trim()));
        log.info("Created student {} (id={})", saved.getRollnumber(), saved.getStudentId());
        return StudentResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> getAllStudents() {
        return repository.findAll().stream().map(StudentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public StudentResponse getStudent(Long id) {
        return StudentResponse.from(findById(id));
    }

    @Transactional(readOnly = true)
    public StudentResponse getStudentByRollnumber(String rollnumber) {
        String normalized = normalizeRollnumber(rollnumber);
        return repository.findByRollnumber(normalized)
                .map(StudentResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student with roll number " + normalized + " not found"));
    }

    @Transactional
    public StudentResponse updateStudent(Long id, StudentRequest request) {
        Student existing = findById(id);
        String newRollnumber = normalizeRollnumber(request.rollnumber());

        if (!newRollnumber.equals(existing.getRollnumber()) && repository.existsByRollnumber(newRollnumber)) {
            throw new DuplicateResourceException("Student with roll number " + newRollnumber + " already exists");
        }

        existing.setRollnumber(newRollnumber);
        existing.setName(request.name().trim());
        existing.setYearOfStudy(request.yearOfStudy());
        existing.setBranch(request.branch().trim());

        Student saved = repository.save(existing);
        log.info("Updated student id={} ({})", saved.getStudentId(), saved.getRollnumber());
        return StudentResponse.from(saved);
    }

    @Transactional
    public void deleteStudent(Long id) {
        Student student = findById(id);
        repository.delete(student);
        log.info("Deleted student id={} ({})", id, student.getRollnumber());
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> search(String name) {
        if (name == null || name.isBlank()) {
            throw new BadRequestException("Search parameter 'name' must not be blank");
        }
        return repository.findByNameContainingIgnoreCase(name.trim()).stream().map(StudentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> getByBranch(String branch) {
        return repository.findByBranchIgnoreCase(branch.trim()).stream().map(StudentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<StudentResponse> getByYearOfStudy(Integer yearOfStudy) {
        if (yearOfStudy == null || yearOfStudy < 1 || yearOfStudy > 4) {
            throw new BadRequestException("Year of study must be 1, 2, 3 or 4");
        }
        return repository.findByYearOfStudy(yearOfStudy).stream().map(StudentResponse::from).toList();
    }

    private Student findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Student with ID " + id + " not found"));
    }
}
