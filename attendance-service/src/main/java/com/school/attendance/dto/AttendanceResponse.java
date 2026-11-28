package com.school.attendance.dto;

import com.school.attendance.entity.Attendance;
import com.school.attendance.entity.AttendanceStatus;

import java.time.LocalDate;

public record AttendanceResponse(
        Long attendanceId,
        String studentrollnumber,
        String subject,
        LocalDate date,
        AttendanceStatus status
) {

    public static AttendanceResponse from(Attendance attendance) {
        return new AttendanceResponse(
                attendance.getAttendanceId(),
                attendance.getStudentrollnumber(),
                attendance.getSubject(),
                attendance.getDate(),
                attendance.getStatus());
    }
}
