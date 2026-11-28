package com.school.result.controller;

import com.school.result.dto.MessageResponse;
import com.school.result.dto.ResultRequest;
import com.school.result.dto.ResultResponse;
import com.school.result.dto.TranscriptResponse;
import com.school.result.service.ResultService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Academic results.
 * ADMIN: everything. FACULTY: add, update and view results (cannot delete).
 */
@RestController
@RequestMapping("/api/results")
public class ResultController {

    private final ResultService service;

    public ResultController(ResultService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public ResponseEntity<ResultResponse> create(@Valid @RequestBody ResultRequest request) {
        ResultResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.resultId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<ResultResponse> getAll() {
        return service.getAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public ResultResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/student/{rollnumber}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<ResultResponse> getByStudent(@PathVariable String rollnumber) {
        return service.getByStudent(rollnumber);
    }

    @GetMapping("/subject/{subject}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<ResultResponse> getBySubject(@PathVariable String subject) {
        return service.getBySubject(subject);
    }

    @GetMapping("/academic-year/{academicYear}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<ResultResponse> getByAcademicYear(@PathVariable String academicYear) {
        return service.getByAcademicYear(academicYear);
    }

    @GetMapping("/semester/{semester}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<ResultResponse> getBySemester(@PathVariable Integer semester) {
        return service.getBySemester(semester);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public ResultResponse update(@PathVariable Long id, @Valid @RequestBody ResultRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MessageResponse delete(@PathVariable Long id) {
        service.delete(id);
        return MessageResponse.of("Result with ID " + id + " deleted successfully");
    }

    /** Semester-wise transcript with SGPA, CGPA and classification. */
    @GetMapping("/student/{rollnumber}/transcript")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public TranscriptResponse getTranscript(@PathVariable String rollnumber) {
        return service.getTranscript(rollnumber);
    }
}
