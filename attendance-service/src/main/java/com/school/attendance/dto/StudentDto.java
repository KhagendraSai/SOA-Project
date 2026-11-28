package com.school.attendance.dto;

/**
 * Student data received from the Student Service (GET /api/students/roll/{rollnumber}).
 */
public record StudentDto(
        Long studentId,
        String rollnumber,
        String name,
        Integer yearOfStudy,
        String branch
) {
}
