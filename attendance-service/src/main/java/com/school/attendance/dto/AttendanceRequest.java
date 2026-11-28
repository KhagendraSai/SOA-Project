package com.school.attendance.dto;

import com.school.attendance.entity.AttendanceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Payload for marking / updating attendance. Date format: yyyy-MM-dd. Status: PRESENT or ABSENT.
 */
public record AttendanceRequest(

        @NotBlank(message = "Student roll number is required")
        @Pattern(regexp = "^[A-Za-z0-9-]{3,20}$",
                message = "Student roll number must be 3-20 characters (letters, digits or '-')")
        String studentrollnumber,

        @NotBlank(message = "Subject is required")
        @Size(min = 2, max = 100, message = "Subject must be between 2 and 100 characters")
        String subject,

        @NotNull(message = "Date is required (format yyyy-MM-dd)")
        @PastOrPresent(message = "Attendance cannot be marked for a future date")
        LocalDate date,

        @NotNull(message = "Status is required (PRESENT or ABSENT)")
        AttendanceStatus status
) {
}
