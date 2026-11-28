package com.school.result.repository;

import com.school.result.entity.Result;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ResultRepository extends JpaRepository<Result, Long> {

    List<Result> findByStudentrollnumberOrderByAcademicYearAscSemesterAscSubjectAsc(String studentrollnumber);

    List<Result> findBySubjectIgnoreCaseOrderByAcademicYearAscSemesterAscStudentrollnumberAsc(String subject);

    List<Result> findByAcademicYearOrderBySemesterAscStudentrollnumberAsc(String academicYear);

    List<Result> findBySemesterOrderByAcademicYearAscStudentrollnumberAsc(Integer semester);

    boolean existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemester(
            String studentrollnumber, String subject, String academicYear, Integer semester);

    boolean existsByStudentrollnumberAndSubjectIgnoreCaseAndAcademicYearAndSemesterAndResultIdNot(
            String studentrollnumber, String subject, String academicYear, Integer semester, Long resultId);
}
