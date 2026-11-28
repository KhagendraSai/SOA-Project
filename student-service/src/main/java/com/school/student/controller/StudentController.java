package com.school.student.controller;

import com.school.student.dto.MessageResponse;
import com.school.student.dto.StudentRequest;
import com.school.student.dto.StudentResponse;
import com.school.student.service.StudentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Student management.
 * ADMIN: full CRUD. FACULTY: read-only.
 * GET /api/students/roll/{rollnumber} is also used by the Attendance and Result services (via OpenFeign).
 */
@RestController
@RequestMapping("/api/students")
public class StudentController {

    private final StudentService service;

    public StudentController(StudentService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<StudentResponse> create(@Valid @RequestBody StudentRequest request) {
        StudentResponse created = service.createStudent(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.studentId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<StudentResponse> getAll() {
        return service.getAllStudents();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public StudentResponse get(@PathVariable Long id) {
        return service.getStudent(id);
    }

    @GetMapping("/roll/{rollnumber}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public StudentResponse getByRollnumber(@PathVariable String rollnumber) {
        return service.getStudentByRollnumber(rollnumber);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public StudentResponse update(@PathVariable Long id, @Valid @RequestBody StudentRequest request) {
        return service.updateStudent(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MessageResponse delete(@PathVariable Long id) {
        service.deleteStudent(id);
        return MessageResponse.of("Student with ID " + id + " deleted successfully");
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<StudentResponse> search(@RequestParam String name) {
        return service.search(name);
    }

    @GetMapping("/branch/{branch}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<StudentResponse> getByBranch(@PathVariable String branch) {
        return service.getByBranch(branch);
    }

    @GetMapping("/year/{yearOfStudy}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<StudentResponse> getByYearOfStudy(@PathVariable Integer yearOfStudy) {
        return service.getByYearOfStudy(yearOfStudy);
    }
}
