package com.school.result.dto;

import com.school.result.entity.Result;

public record ResultResponse(
        Long resultId,
        String studentrollnumber,
        String subject,
        String grade,
        String academicYear,
        Integer semester
) {

    public static ResultResponse from(Result result) {
        return new ResultResponse(
                result.getResultId(),
                result.getStudentrollnumber(),
                result.getSubject(),
                result.getGrade(),
                result.getAcademicYear(),
                result.getSemester());
    }
}
