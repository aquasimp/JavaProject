package com.xnacro.hazri.server.course;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface CourseRepository extends JpaRepository<Course, UUID> {

    @Query("""
            SELECT DISTINCT c FROM Course c
            LEFT JOIN CourseTeacher ct ON ct.id.courseId = c.id
            WHERE c.ownerTeacherId = :teacherId OR ct.id.teacherId = :teacherId
            ORDER BY c.createdAt DESC
            """)
    List<Course> findForTeacher(UUID teacherId);

    @Query("""
            SELECT c FROM Course c
            JOIN Enrollment e ON e.courseId = c.id
            WHERE e.studentId = :studentId
            ORDER BY c.code ASC
            """)
    List<Course> findForStudent(UUID studentId);
}
