package com.school.attendance.service;

import com.school.attendance.client.StudentClient;
import com.school.attendance.dto.StudentDto;
import com.school.attendance.exception.ResourceNotFoundException;
import com.school.attendance.exception.ServiceUnavailableException;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Verifies that a roll number belongs to a registered student by calling the Student Service,
 * and translates every remote failure into a clear domain exception:
 * <ul>
 *     <li>404 from Student Service           -> {@link ResourceNotFoundException} (HTTP 404)</li>
 *     <li>service down / no instance / timeout / 5xx / invalid response -> {@link ServiceUnavailableException} (HTTP 503)</li>
 * </ul>
 */
@Service
public class StudentVerificationService {

    private static final Logger log = LoggerFactory.getLogger(StudentVerificationService.class);

    private final StudentClient studentClient;

    public StudentVerificationService(StudentClient studentClient) {
        this.studentClient = studentClient;
    }

    public StudentDto verifyStudentExists(String rollnumber) {
        try {
            StudentDto student = studentClient.getStudentByRollnumber(rollnumber);
            if (student == null || student.rollnumber() == null) {
                throw new ServiceUnavailableException("Student Service returned an invalid response");
            }
            return student;
        } catch (FeignException.NotFound e) {
            log.warn("Student {} not found in Student Service", rollnumber);
            throw new ResourceNotFoundException("Student with roll number " + rollnumber + " not found");
        } catch (FeignException e) {
            log.error("Student Service call failed for {} (status {}): {}", rollnumber, e.status(), e.getMessage());
            throw new ServiceUnavailableException(
                    "Student Service is currently unavailable. Please try again later.", e);
        }
    }
}
