package com.school.result.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Payload for adding / updating a result.
 * grade: O, A+, A, B+, B, C, P or F. academicYear: "YYYY-YYYY" (e.g. 2025-2026). semester: 1-8.
 */
public record ResultRequest(

        @NotBlank(message = "Student roll number is required")
        @Pattern(regexp = "^[A-Za-z0-9-]{3,20}$",
                message = "Student roll number must be 3-20 characters (letters, digits or '-')")
        String studentrollnumber,

        @NotBlank(message = "Subject is required")
        @Size(min = 2, max = 100, message = "Subject must be between 2 and 100 characters")
        String subject,

        @NotBlank(message = "Grade is required")
        @Pattern(regexp = "(?i)^\\s*(O|A\\+|A|B\\+|B|C|P|F)\\s*$",
                message = "Grade must be one of O, A+, A, B+, B, C, P, F")
        String grade,

        @NotBlank(message = "Academic year is required")
        @Pattern(regexp = "^\\d{4}-\\d{4}$", message = "Academic year must be in the format YYYY-YYYY, e.g. 2025-2026")
        String academicYear,

        @NotNull(message = "Semester is required")
        @Min(value = 1, message = "Semester must be between 1 and 8")
        @Max(value = 8, message = "Semester must be between 1 and 8")
        Integer semester
) {
}
