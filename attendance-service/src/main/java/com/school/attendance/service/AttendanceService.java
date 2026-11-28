package com.school.attendance.service;

import com.school.attendance.dto.*;
import com.school.attendance.entity.Attendance;
import com.school.attendance.entity.AttendanceStatus;
import com.school.attendance.exception.DuplicateResourceException;
import com.school.attendance.exception.ResourceNotFoundException;
import com.school.attendance.repository.AttendanceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AttendanceService {

    private static final Logger log = LoggerFactory.getLogger(AttendanceService.class);

    private final AttendanceRepository repository;
    private final StudentVerificationService studentVerificationService;
    private final double minimumPercentage;

    public AttendanceService(AttendanceRepository repository,
                             StudentVerificationService studentVerificationService,
                             @Value("${attendance.minimum-percentage:75}") double minimumPercentage) {
        this.repository = repository;
        this.studentVerificationService = studentVerificationService;
        this.minimumPercentage = minimumPercentage;
    }

    // ------------------------------------------------------------------ helpers

    public static String normalizeRollnumber(String rollnumber) {
        return rollnumber == null ? null : rollnumber.trim().toUpperCase(Locale.ROOT);
    }

    public static String normalizeSubject(String subject) {
        return subject == null ? null : subject.trim().replaceAll("\\s+", " ");
    }

    /** Attendance Percentage = (present / total) x 100, rounded half-up to 2 decimals; 0 when there are no classes. */
    public static double calculatePercentage(long present, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(present * 100.0 / total).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static long countPresent(Collection<Attendance> records) {
        return records.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
    }

    // ------------------------------------------------------------------ CRUD

    @Transactional
    public AttendanceResponse markAttendance(AttendanceRequest request) {
        String rollnumber = normalizeRollnumber(request.studentrollnumber());
        String subject = normalizeSubject(request.subject());

        studentVerificationService.verifyStudentExists(rollnumber);

        if (repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDate(rollnumber, subject, request.date())) {
            throw new DuplicateResourceException("Attendance already marked for student " + rollnumber
                    + " in " + subject + " on " + request.date());
        }

        Attendance saved = repository.save(new Attendance(rollnumber, subject, request.date(), request.status()));
        log.info("Marked {} for {} in {} on {} (id={})",
                saved.getStatus(), rollnumber, subject, saved.getDate(), saved.getAttendanceId());
        return AttendanceResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> getAll() {
        return repository.findAll().stream().map(AttendanceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AttendanceResponse getById(Long id) {
        return AttendanceResponse.from(findById(id));
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> getByStudent(String rollnumber) {
        return repository.findByStudentrollnumberOrderByDateAsc(normalizeRollnumber(rollnumber)).stream()
                .map(AttendanceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> getBySubject(String subject) {
        return repository.findBySubjectIgnoreCaseOrderByDateAsc(normalizeSubject(subject)).stream()
                .map(AttendanceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> getByDate(LocalDate date) {
        return repository.findByDateOrderByStudentrollnumberAsc(date).stream()
                .map(AttendanceResponse::from).toList();
    }

    @Transactional
    public AttendanceResponse update(Long id, AttendanceRequest request) {
        Attendance existing = findById(id);
        String rollnumber = normalizeRollnumber(request.studentrollnumber());
        String subject = normalizeSubject(request.subject());

        if (!rollnumber.equals(existing.getStudentrollnumber())) {
            studentVerificationService.verifyStudentExists(rollnumber);
        }
        if (repository.existsByStudentrollnumberAndSubjectIgnoreCaseAndDateAndAttendanceIdNot(
                rollnumber, subject, request.date(), id)) {
            throw new DuplicateResourceException("Another attendance record already exists for student "
                    + rollnumber + " in " + subject + " on " + request.date());
        }

        existing.setStudentrollnumber(rollnumber);
        existing.setSubject(subject);
        existing.setDate(request.date());
        existing.setStatus(request.status());
        Attendance saved = repository.save(existing);
        log.info("Updated attendance id={} -> {} {} {} {}", id, rollnumber, subject, saved.getDate(), saved.getStatus());
        return AttendanceResponse.from(saved);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findById(id));
        log.info("Deleted attendance id={}", id);
    }

    // ------------------------------------------------------------------ statistics

    @Transactional(readOnly = true)
    public AttendancePercentageResponse getPercentage(String rollnumber) {
        String normalized = normalizeRollnumber(rollnumber);
        studentVerificationService.verifyStudentExists(normalized);

        List<Attendance> records = repository.findByStudentrollnumberOrderByDateAsc(normalized);
        long total = records.size();
        long present = countPresent(records);
        return new AttendancePercentageResponse(normalized, total, present, total - present,
                calculatePercentage(present, total));
    }

    @Transactional(readOnly = true)
    public AttendanceSummaryResponse getSummary(String rollnumber) {
        String normalized = normalizeRollnumber(rollnumber);
        StudentDto student = studentVerificationService.verifyStudentExists(normalized);

        List<Attendance> records = repository.findByStudentrollnumberOrderByDateAsc(normalized);
        long total = records.size();
        long present = countPresent(records);
        double percentage = calculatePercentage(present, total);

        String status;
        if (total == 0) {
            status = "NO_RECORDS";
        } else {
            status = percentage >= minimumPercentage ? "SATISFACTORY" : "SHORTAGE";
        }

        return new AttendanceSummaryResponse(normalized, student.name(), total, present, total - present,
                percentage, minimumPercentage, status, subjectWise(records));
    }

    /** Subject-wise statistics across all students (or one student when rollnumber is given). */
    @Transactional(readOnly = true)
    public List<SubjectAttendanceStats> getSubjectWiseStatistics(String rollnumber) {
        List<Attendance> records = rollnumber == null || rollnumber.isBlank()
                ? repository.findAll()
                : repository.findByStudentrollnumberOrderByDateAsc(normalizeRollnumber(rollnumber));
        return subjectWise(records);
    }

    @Transactional(readOnly = true)
    public SubjectStatisticsResponse getSubjectStatistics(String subject) {
        String normalized = normalizeSubject(subject);
        List<Attendance> records = repository.findBySubjectIgnoreCaseOrderByDateAsc(normalized);
        if (records.isEmpty()) {
            throw new ResourceNotFoundException("No attendance records found for subject " + normalized);
        }

        long total = records.size();
        long present = countPresent(records);
        long sessions = records.stream().map(Attendance::getDate).distinct().count();

        List<StudentAttendanceStats> studentWise = records.stream()
                .collect(Collectors.groupingBy(Attendance::getStudentrollnumber, TreeMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(e -> {
                    long t = e.getValue().size();
                    long p = countPresent(e.getValue());
                    return new StudentAttendanceStats(e.getKey(), t, p, t - p, calculatePercentage(p, t));
                })
                .toList();
        long belowMinimum = studentWise.stream()
                .filter(s -> s.attendancePercentage() < minimumPercentage).count();

        return new SubjectStatisticsResponse(records.get(0).getSubject(), total, sessions, present, total - present,
                calculatePercentage(present, total), belowMinimum, studentWise);
    }

    private List<SubjectAttendanceStats> subjectWise(List<Attendance> records) {
        // group case-insensitively, keep the first spelling seen as the display name
        Map<String, List<Attendance>> bySubject = records.stream()
                .collect(Collectors.groupingBy(a -> a.getSubject().toLowerCase(Locale.ROOT),
                        TreeMap::new, Collectors.toList()));
        return bySubject.values().stream()
                .map(list -> {
                    long t = list.size();
                    long p = countPresent(list);
                    return new SubjectAttendanceStats(list.get(0).getSubject(), t, p, t - p, calculatePercentage(p, t));
                })
                .toList();
    }

    private Attendance findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance record with ID " + id + " not found"));
    }
}
