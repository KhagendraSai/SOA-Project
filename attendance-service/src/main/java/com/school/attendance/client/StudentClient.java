package com.school.attendance.client;

import com.school.attendance.dto.StudentDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * OpenFeign client for the Student Service. "STUDENT-SERVICE" is resolved through Eureka and
 * load-balanced by Spring Cloud LoadBalancer - no hard-coded host or port.
 * The caller's JWT is forwarded by the global interceptor in FeignClientConfig.
 */
@FeignClient(name = "STUDENT-SERVICE")
public interface StudentClient {

    @GetMapping("/api/students/roll/{rollnumber}")
    StudentDto getStudentByRollnumber(@PathVariable("rollnumber") String rollnumber);
}
