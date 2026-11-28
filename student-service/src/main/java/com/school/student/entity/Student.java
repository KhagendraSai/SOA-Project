package com.school.student.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.Check;

/**
 * Student master record (PS031).
 * Fields are exactly: studentId, rollnumber, name, yearOfStudy, branch.
 */
@Entity
@Table(name = "students",
        uniqueConstraints = @UniqueConstraint(name = "uk_students_rollnumber", columnNames = "rollnumber"))
@Check(constraints = "year_of_study BETWEEN 1 AND 4")
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "student_id")
    private Long studentId;

    @NotBlank
    @Size(max = 20)
    @Column(name = "rollnumber", nullable = false, unique = true, length = 20)
    private String rollnumber;

    @NotBlank
    @Size(max = 100)
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @NotNull
    @Min(1)
    @Max(4)
    @Column(name = "year_of_study", nullable = false)
    private Integer yearOfStudy;

    @NotBlank
    @Size(max = 100)
    @Column(name = "branch", nullable = false, length = 100)
    private String branch;

    public Student() {
    }

    public Student(String rollnumber, String name, Integer yearOfStudy, String branch) {
        this.rollnumber = rollnumber;
        this.name = name;
        this.yearOfStudy = yearOfStudy;
        this.branch = branch;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public String getRollnumber() {
        return rollnumber;
    }

    public void setRollnumber(String rollnumber) {
        this.rollnumber = rollnumber;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getYearOfStudy() {
        return yearOfStudy;
    }

    public void setYearOfStudy(Integer yearOfStudy) {
        this.yearOfStudy = yearOfStudy;
    }

    public String getBranch() {
        return branch;
    }

    public void setBranch(String branch) {
        this.branch = branch;
    }
}
