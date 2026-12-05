package com.xnacro.hazri.server.course;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CourseTeacherRepository extends JpaRepository<CourseTeacher, CourseTeacher.Id> {

    boolean existsByIdCourseIdAndIdTeacherId(UUID courseId, UUID teacherId);

    List<CourseTeacher> findByIdCourseId(UUID courseId);
}
