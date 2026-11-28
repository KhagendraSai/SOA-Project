package com.school.result.service;

import com.school.result.client.AttendanceClient;
import com.school.result.dto.*;
import com.school.result.entity.Result;
import com.school.result.exception.ResourceNotFoundException;
import com.school.result.exception.ServiceUnavailableException;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Student Academic Performance Dashboard.
 * <p>
 * Orchestrates three services without copying their data:
 * <ol>
 *     <li>Student Service    - profile (mandatory: 404 if the student does not exist, 503 if the service is down)</li>
 *     <li>Attendance Service - attendance summary (optional: the dashboard degrades gracefully with a warning)</li>
 *     <li>Result Service     - grades, SGPA and CGPA (local data)</li>
 * </ol>
 * Call graph: Result -> Student, Result -> Attendance -> Student. There is no cycle.
 */
@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);
    static final String ATTENDANCE_UNAVAILABLE =
            "Attendance Service is currently unavailable - attendance data is not included";

    private final StudentVerificationService studentVerificationService;
    private final AttendanceClient attendanceClient;
    private final ResultService resultService;
    private final double minimumAttendance;

    public DashboardService(StudentVerificationService studentVerificationService,
                            AttendanceClient attendanceClient,
                            ResultService resultService,
                            @Value("${attendance.minimum-percentage:75}") double minimumAttendance) {
        this.studentVerificationService = studentVerificationService;
        this.attendanceClient = attendanceClient;
        this.resultService = resultService;
        this.minimumAttendance = minimumAttendance;
    }

    // ------------------------------------------------------------------ public API

    public StudentDashboardResponse getDashboard(String rollnumber) {
        String normalized = ResultService.normalizeRollnumber(rollnumber);
        StudentDto student = studentVerificationService.verifyStudentExists(normalized);

        List<String> warnings = new ArrayList<>();
        AttendanceSummaryDto attendance = fetchAttendanceOptional(normalized, warnings);
        List<Result> results = resultService.findStudentResults(normalized);
        if (results.isEmpty()) {
            warnings.add("No academic results have been published for this student yet");
        }

        List<SubjectPerformance> subjects = mergeSubjects(attendance, results);
        PerformanceSummary summary = summarise(attendance, results);

        log.info("Dashboard generated for {} ({} subjects, {} warnings)", normalized, subjects.size(), warnings.size());
        return new StudentDashboardResponse(student, attendance, AcademicCalculator.semesterRecords(results),
                subjects, summary, warnings, LocalDateTime.now());
    }

    /** Attendance summary only; here the Attendance Service is mandatory (503 if it is down). */
    public AttendanceSummaryDto getAttendanceSummary(String rollnumber) {
        String normalized = ResultService.normalizeRollnumber(rollnumber);
        studentVerificationService.verifyStudentExists(normalized);
        try {
            return attendanceClient.getAttendanceSummary(normalized);
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("No attendance data found for student " + normalized);
        } catch (FeignException e) {
            log.error("Attendance Service call failed for {} (status {})", normalized, e.status());
            throw new ServiceUnavailableException(ATTENDANCE_UNAVAILABLE, e);
        }
    }

    /** Subject-wise performance: attendance and latest grade per subject. */
    public List<SubjectPerformance> getSubjectPerformance(String rollnumber) {
        String normalized = ResultService.normalizeRollnumber(rollnumber);
        studentVerificationService.verifyStudentExists(normalized);
        List<String> ignored = new ArrayList<>();
        return mergeSubjects(fetchAttendanceOptional(normalized, ignored), resultService.findStudentResults(normalized));
    }

    // ------------------------------------------------------------------ internals

    private AttendanceSummaryDto fetchAttendanceOptional(String rollnumber, List<String> warnings) {
        try {
            return attendanceClient.getAttendanceSummary(rollnumber);
        } catch (FeignException.NotFound e) {
            warnings.add("No attendance data found for this student");
        } catch (FeignException e) {
            log.warn("Attendance Service unavailable while building dashboard for {} (status {})",
                    rollnumber, e.status());
            warnings.add(ATTENDANCE_UNAVAILABLE);
        }
        return null;
    }

    List<SubjectPerformance> mergeSubjects(AttendanceSummaryDto attendance, List<Result> results) {
        // latest result per subject (results are ordered chronologically)
        Map<String, Result> latestResult = new TreeMap<>();
        for (Result r : results) {
            latestResult.put(r.getSubject().toLowerCase(Locale.ROOT), r);
        }
        Map<String, SubjectAttendanceDto> attendanceBySubject = new TreeMap<>();
        if (attendance != null && attendance.subjectWise() != null) {
            for (SubjectAttendanceDto s : attendance.subjectWise()) {
                attendanceBySubject.put(s.subject().toLowerCase(Locale.ROOT), s);
            }
        }

        Set<String> subjectKeys = new TreeSet<>();
        subjectKeys.addAll(latestResult.keySet());
        subjectKeys.addAll(attendanceBySubject.keySet());

        List<SubjectPerformance> merged = new ArrayList<>();
        for (String key : subjectKeys) {
            Result r = latestResult.get(key);
            SubjectAttendanceDto a = attendanceBySubject.get(key);
            String name = r != null ? r.getSubject() : a.subject();
            Integer points = r != null ? GradeScale.points(r.getGrade()) : null;
            merged.add(new SubjectPerformance(
                    name,
                    a != null ? a.totalClasses() : null,
                    a != null ? a.presentClasses() : null,
                    a != null ? a.absentClasses() : null,
                    a != null ? a.attendancePercentage() : null,
                    r != null ? r.getGrade() : null,
                    points,
                    r != null ? r.getAcademicYear() : null,
                    r != null ? r.getSemester() : null,
                    remark(a, points)));
        }
        return merged;
    }

    private String remark(SubjectAttendanceDto attendance, Integer points) {
        List<String> parts = new ArrayList<>();
        if (points != null) {
            if (points == 0) {
                parts.add("Backlog - re-examination required");
            } else if (points >= 9) {
                parts.add("Excellent grade");
            } else if (points >= 7) {
                parts.add("Good grade");
            } else {
                parts.add("Needs improvement in grade");
            }
        } else {
            parts.add("Result not yet published");
        }
        if (attendance != null && attendance.totalClasses() > 0
                && attendance.attendancePercentage() < minimumAttendance) {
            parts.add("Attendance below " + (int) minimumAttendance + "%");
        }
        return String.join("; ", parts);
    }

    PerformanceSummary summarise(AttendanceSummaryDto attendance, List<Result> results) {
        int failed = (int) results.stream().filter(r -> !GradeScale.isPass(r.getGrade())).count();
        Double cgpa = results.isEmpty() ? null : AcademicCalculator.averagePoints(results);
        String standing = results.isEmpty() ? "NO RESULTS" : GradeScale.classify(cgpa, failed > 0);

        List<String> backlogs = results.stream()
                .filter(r -> !GradeScale.isPass(r.getGrade()))
                .map(r -> r.getSubject() + " (" + r.getAcademicYear() + ", semester " + r.getSemester() + ")")
                .toList();
        int bestPoints = results.stream().mapToInt(r -> GradeScale.points(r.getGrade())).max().orElse(0);
        List<String> topSubjects = bestPoints == 0 ? List.of() : results.stream()
                .filter(r -> GradeScale.points(r.getGrade()) == bestPoints)
                .map(Result::getSubject).distinct().toList();

        boolean hasAttendance = attendance != null && attendance.totalClasses() > 0;
        Double attendancePct = hasAttendance ? attendance.attendancePercentage() : null;
        String attendanceStatus = attendance == null ? "UNAVAILABLE" : attendance.attendanceStatus();

        List<String> remarks = new ArrayList<>();
        String rating;
        if (results.isEmpty() && !hasAttendance) {
            rating = "INSUFFICIENT_DATA";
            remarks.add("Not enough attendance or result data to rate performance yet");
        } else {
            boolean shortage = hasAttendance && attendancePct < minimumAttendance;
            if (failed > 0 || shortage) {
                rating = "AT_RISK";
            } else if (cgpa != null && cgpa >= 8.5 && (!hasAttendance || attendancePct >= 85)) {
                rating = "EXCELLENT";
            } else if (cgpa == null || cgpa >= 7.0) {
                rating = "GOOD";
            } else {
                rating = "AVERAGE";
            }
            if (failed > 0) {
                remarks.add(failed + " backlog subject(s) must be cleared");
            }
            if (shortage) {
                remarks.add("Overall attendance " + attendancePct + "% is below the required "
                        + minimumAttendance + "%");
            }
            if (cgpa != null) {
                remarks.add("CGPA " + cgpa + " - " + standing);
            }
            if (hasAttendance && !shortage) {
                remarks.add("Attendance requirement met (" + attendancePct + "%)");
            }
        }

        return new PerformanceSummary(cgpa, standing, attendancePct, attendanceStatus, results.size(),
                results.size() - failed, failed, backlogs, topSubjects, rating, remarks);
    }
}
