package com.school.attendance.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Attendance record (PS031).
 * Fields are exactly: attendanceId, studentrollnumber, subject, date, status.
 * A student can have only one record per subject per date.
 */
@Entity
@Table(name = "attendance",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_attendance_student_subject_date",
                columnNames = {"studentrollnumber", "subject", "attendance_date"}),
        indexes = {
                @Index(name = "idx_attendance_rollnumber", columnList = "studentrollnumber"),
                @Index(name = "idx_attendance_subject", columnList = "subject"),
                @Index(name = "idx_attendance_date", columnList = "attendance_date")
        })
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "attendance_id")
    private Long attendanceId;

    @NotBlank
    @Size(max = 20)
    @Column(name = "studentrollnumber", nullable = false, length = 20)
    private String studentrollnumber;

    @NotBlank
    @Size(max = 100)
    @Column(name = "subject", nullable = false, length = 100)
    private String subject;

    /** "date" is a reserved word in several databases, so the column is named attendance_date. */
    @NotNull
    @Column(name = "attendance_date", nullable = false)
    private LocalDate date;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private AttendanceStatus status;

    public Attendance() {
    }

    public Attendance(String studentrollnumber, String subject, LocalDate date, AttendanceStatus status) {
        this.studentrollnumber = studentrollnumber;
        this.subject = subject;
        this.date = date;
        this.status = status;
    }

    public Long getAttendanceId() {
        return attendanceId;
    }

    public void setAttendanceId(Long attendanceId) {
        this.attendanceId = attendanceId;
    }

    public String getStudentrollnumber() {
        return studentrollnumber;
    }

    public void setStudentrollnumber(String studentrollnumber) {
        this.studentrollnumber = studentrollnumber;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public AttendanceStatus getStatus() {
        return status;
    }

    public void setStatus(AttendanceStatus status) {
        this.status = status;
    }
}
