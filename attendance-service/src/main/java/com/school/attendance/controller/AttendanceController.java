package com.school.attendance.controller;

import com.school.attendance.dto.*;
import com.school.attendance.service.AttendanceService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

/**
 * Attendance management.
 * ADMIN: everything. FACULTY: mark, update and view attendance (cannot delete).
 */
@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private final AttendanceService service;

    public AttendanceController(AttendanceService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public ResponseEntity<AttendanceResponse> mark(@Valid @RequestBody AttendanceRequest request) {
        AttendanceResponse created = service.markAttendance(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.attendanceId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<AttendanceResponse> getAll() {
        return service.getAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public AttendanceResponse getById(@PathVariable Long id) {
        return service.getById(id);
    }

    @GetMapping("/student/{rollnumber}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<AttendanceResponse> getByStudent(@PathVariable String rollnumber) {
        return service.getByStudent(rollnumber);
    }

    @GetMapping("/subject/{subject}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<AttendanceResponse> getBySubject(@PathVariable String subject) {
        return service.getBySubject(subject);
    }

    @GetMapping("/date/{date}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<AttendanceResponse> getByDate(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.getByDate(date);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public AttendanceResponse update(@PathVariable Long id, @Valid @RequestBody AttendanceRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MessageResponse delete(@PathVariable Long id) {
        service.delete(id);
        return MessageResponse.of("Attendance record with ID " + id + " deleted successfully");
    }

    /** Attendance Percentage = (Present / Total) x 100 for one student. */
    @GetMapping("/student/{rollnumber}/percentage")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public AttendancePercentageResponse getPercentage(@PathVariable String rollnumber) {
        return service.getPercentage(rollnumber);
    }

    /** Overall + subject-wise attendance for one student (used by the academic dashboard). */
    @GetMapping("/student/{rollnumber}/summary")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public AttendanceSummaryResponse getSummary(@PathVariable String rollnumber) {
        return service.getSummary(rollnumber);
    }

    /** Subject-wise statistics across all students, optionally filtered by ?rollnumber=. */
    @GetMapping("/statistics/subjects")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<SubjectAttendanceStats> getSubjectWiseStatistics(
            @RequestParam(required = false) String rollnumber) {
        return service.getSubjectWiseStatistics(rollnumber);
    }

    /** Detailed statistics for one subject, including a student-wise breakdown. */
    @GetMapping("/subject/{subject}/statistics")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public SubjectStatisticsResponse getSubjectStatistics(@PathVariable String subject) {
        return service.getSubjectStatistics(subject);
    }
}
