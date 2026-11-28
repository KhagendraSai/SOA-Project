package com.school.result.controller;

import com.school.result.dto.AttendanceSummaryDto;
import com.school.result.dto.StudentDashboardResponse;
import com.school.result.dto.SubjectPerformance;
import com.school.result.service.DashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Review 3 feature - Student Academic Performance Dashboard.
 * Exposed through the API Gateway at /api/dashboard/**.
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /** Full dashboard: profile, attendance, semester-wise grades, subject-wise performance and summary. */
    @GetMapping("/student/{rollnumber}")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public StudentDashboardResponse getDashboard(@PathVariable String rollnumber) {
        return dashboardService.getDashboard(rollnumber);
    }

    /** Attendance summary (total / present / absent / percentage / subject-wise). */
    @GetMapping("/student/{rollnumber}/attendance")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public AttendanceSummaryDto getAttendanceSummary(@PathVariable String rollnumber) {
        return dashboardService.getAttendanceSummary(rollnumber);
    }

    /** Subject-wise attendance and grades side by side. */
    @GetMapping("/student/{rollnumber}/subjects")
    @PreAuthorize("hasAnyRole('ADMIN','FACULTY')")
    public List<SubjectPerformance> getSubjectPerformance(@PathVariable String rollnumber) {
        return dashboardService.getSubjectPerformance(rollnumber);
    }
}
