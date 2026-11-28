package com.school.student.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Payload for creating / updating a student.
 */
public record StudentRequest(

        @NotBlank(message = "Roll number is required")
        @Pattern(regexp = "^[A-Za-z0-9-]{3,20}$",
                message = "Roll number must be 3-20 characters (letters, digits or '-')")
        String rollnumber,

        @NotBlank(message = "Name is required")
        @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
        @Pattern(regexp = "^[A-Za-z][A-Za-z .'-]*$",
                message = "Name may only contain letters, spaces, dots, apostrophes and hyphens")
        String name,

        @NotNull(message = "Year of study is required")
        @Min(value = 1, message = "Year of study must be 1, 2, 3 or 4")
        @Max(value = 4, message = "Year of study must be 1, 2, 3 or 4")
        Integer yearOfStudy,

        @NotBlank(message = "Branch is required")
        @Size(min = 2, max = 100, message = "Branch must be between 2 and 100 characters")
        String branch
) {
}
