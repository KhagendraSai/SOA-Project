package com.school.attendance.repository;

import com.school.attendance.entity.Attendance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    List<Attendance> findByStudentrollnumberOrderByDateAsc(String studentrollnumber);

    List<Attendance> findBySubjectIgnoreCaseOrderByDateAsc(String subject);

    List<Attendance> findByDateOrderByStudentrollnumberAsc(LocalDate date);

    boolean existsByStudentrollnumberAndSubjectIgnoreCaseAndDate(String studentrollnumber, String subject,
                                                                 LocalDate date);

    boolean existsByStudentrollnumberAndSubjectIgnoreCaseAndDateAndAttendanceIdNot(String studentrollnumber,
                                                                                  String subject,
                                                                                  LocalDate date,
                                                                                  Long attendanceId);
}
