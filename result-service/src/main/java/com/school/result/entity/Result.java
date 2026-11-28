package com.school.result.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.Check;

/**
 * Academic result (PS031).
 * Fields are exactly: resultId, studentrollnumber, subject, grade, academicYear, semester.
 * A student can have only one result per subject, academic year and semester.
 */
@Entity
@Table(name = "results",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_results_student_subject_year_semester",
                columnNames = {"studentrollnumber", "subject", "academic_year", "semester"}),
        indexes = {
                @Index(name = "idx_results_rollnumber", columnList = "studentrollnumber"),
                @Index(name = "idx_results_subject", columnList = "subject")
        })
@Check(constraints = "semester BETWEEN 1 AND 8")
public class Result {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "result_id")
    private Long resultId;

    @NotBlank
    @Size(max = 20)
    @Column(name = "studentrollnumber", nullable = false, length = 20)
    private String studentrollnumber;

    @NotBlank
    @Size(max = 100)
    @Column(name = "subject", nullable = false, length = 100)
    private String subject;

    @NotBlank
    @Size(max = 2)
    @Column(name = "grade", nullable = false, length = 2)
    private String grade;

    @NotBlank
    @Size(max = 9)
    @Column(name = "academic_year", nullable = false, length = 9)
    private String academicYear;

    @NotNull
    @Min(1)
    @Max(8)
    @Column(name = "semester", nullable = false)
    private Integer semester;

    public Result() {
    }

    public Result(String studentrollnumber, String subject, String grade, String academicYear, Integer semester) {
        this.studentrollnumber = studentrollnumber;
        this.subject = subject;
        this.grade = grade;
        this.academicYear = academicYear;
        this.semester = semester;
    }

    public Long getResultId() {
        return resultId;
    }

    public void setResultId(Long resultId) {
        this.resultId = resultId;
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

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public Integer getSemester() {
        return semester;
    }

    public void setSemester(Integer semester) {
        this.semester = semester;
    }
}
