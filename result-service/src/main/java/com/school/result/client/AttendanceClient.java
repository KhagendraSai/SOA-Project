package com.school.result.client;

import com.school.result.dto.AttendanceSummaryDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * OpenFeign client for the Attendance Service, resolved through Eureka ("ATTENDANCE-SERVICE")
 * and load-balanced by Spring Cloud LoadBalancer. Used only by the academic dashboard.
 */
@FeignClient(name = "ATTENDANCE-SERVICE")
public interface AttendanceClient {

    @GetMapping("/api/attendance/student/{rollnumber}/summary")
    AttendanceSummaryDto getAttendanceSummary(@PathVariable("rollnumber") String rollnumber);
}
