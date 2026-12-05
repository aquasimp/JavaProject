package com.xnacro.hazri.server.course;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnrollmentRepository extends JpaRepository<Enrollment, UUID> {

    boolean existsByCourseIdAndStudentId(UUID courseId, UUID studentId);

    List<Enrollment> findByCourseId(UUID courseId);

    List<Enrollment> findByStudentId(UUID studentId);
}
