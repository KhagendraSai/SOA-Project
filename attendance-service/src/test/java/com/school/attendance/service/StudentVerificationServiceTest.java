package com.school.attendance.service;

import com.school.attendance.client.StudentClient;
import com.school.attendance.dto.StudentDto;
import com.school.attendance.exception.ResourceNotFoundException;
import com.school.attendance.exception.ServiceUnavailableException;
import feign.FeignException;
import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies how failures of the Student Service are translated (inter-service error handling).
 */
@ExtendWith(MockitoExtension.class)
class StudentVerificationServiceTest {

    private static final Request REQUEST = Request.create(Request.HttpMethod.GET,
            "http://STUDENT-SERVICE/api/students/roll/21CS001", Collections.emptyMap(), null,
            StandardCharsets.UTF_8, null);

    @Mock
    private StudentClient studentClient;

    @InjectMocks
    private StudentVerificationService verificationService;

    @Test
    void existingStudentIsReturned() {
        StudentDto student = new StudentDto(1L, "21CS001", "Ananya Sharma", 2, "CSE");
        when(studentClient.getStudentByRollnumber("21CS001")).thenReturn(student);

        assertThat(verificationService.verifyStudentExists("21CS001")).isEqualTo(student);
    }

    @Test
    void notFoundFromStudentServiceBecomesResourceNotFound() {
        when(studentClient.getStudentByRollnumber("21CS001"))
                .thenThrow(new FeignException.NotFound("Not Found", REQUEST, null, null));

        assertThatThrownBy(() -> verificationService.verifyStudentExists("21CS001"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Student with roll number 21CS001 not found");
    }

    @Test
    void noAvailableInstanceBecomesServiceUnavailable() {
        when(studentClient.getStudentByRollnumber("21CS001"))
                .thenThrow(new FeignException.ServiceUnavailable(
                        "Load balancer does not contain an instance for the service STUDENT-SERVICE",
                        REQUEST, null, null));

        assertThatThrownBy(() -> verificationService.verifyStudentExists("21CS001"))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("unavailable");
    }

    @Test
    void connectionFailureOrTimeoutBecomesServiceUnavailable() {
        when(studentClient.getStudentByRollnumber("21CS001")).thenThrow(mock(RetryableException.class));

        assertThatThrownBy(() -> verificationService.verifyStudentExists("21CS001"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void internalServerErrorBecomesServiceUnavailable() {
        when(studentClient.getStudentByRollnumber("21CS001"))
                .thenThrow(new FeignException.InternalServerError("boom", REQUEST, null, null));

        assertThatThrownBy(() -> verificationService.verifyStudentExists("21CS001"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void emptyResponseIsTreatedAsInvalid() {
        when(studentClient.getStudentByRollnumber("21CS001")).thenReturn(null);

        assertThatThrownBy(() -> verificationService.verifyStudentExists("21CS001"))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("invalid response");
    }
}
