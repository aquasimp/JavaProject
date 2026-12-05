package com.xnacro.hazri.server.course;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface EnrollmentRepository extends JpaRepository<Enrollment, UUID> {

    boolean existsByCourseIdAndStudentId(UUID courseId, UUID studentId);

    List<Enrollment> findByCourseId(UUID courseId);

    List<Enrollment> findByStudentId(UUID studentId);

    @Query("""
            SELECT COUNT(e) > 0 FROM Enrollment e
            JOIN Course c ON c.id = e.courseId
            LEFT JOIN CourseTeacher ct ON ct.id.courseId = c.id
            WHERE e.studentId = :studentId
              AND (c.ownerTeacherId = :teacherId OR ct.id.teacherId = :teacherId)
            """)
    boolean teacherTeachesStudent(UUID teacherId, UUID studentId);
}
