package com.school.student.dto;

import com.school.student.entity.Student;

/**
 * Student view returned to clients and to the Attendance / Result services.
 */
public record StudentResponse(
        Long studentId,
        String rollnumber,
        String name,
        Integer yearOfStudy,
        String branch
) {

    public static StudentResponse from(Student student) {
        return new StudentResponse(
                student.getStudentId(),
                student.getRollnumber(),
                student.getName(),
                student.getYearOfStudy(),
                student.getBranch());
    }
}
