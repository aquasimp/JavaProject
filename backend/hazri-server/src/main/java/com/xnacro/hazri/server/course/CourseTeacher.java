package com.xnacro.hazri.server.course;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Co-teacher association granting session management permissions on a course.
 */
@Entity
@Table(name = "course_teachers")
public class CourseTeacher {

    @Embeddable
    public static class Id implements Serializable {

        @Column(name = "course_id", nullable = false)
        private UUID courseId;

        @Column(name = "teacher_id", nullable = false)
        private UUID teacherId;

        protected Id() {
        }

        public Id(UUID courseId, UUID teacherId) {
            this.courseId = Objects.requireNonNull(courseId);
            this.teacherId = Objects.requireNonNull(teacherId);
        }

        public UUID getCourseId() { return courseId; }
        public UUID getTeacherId() { return teacherId; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Id other)) return false;
            return Objects.equals(courseId, other.courseId) && Objects.equals(teacherId, other.teacherId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(courseId, teacherId);
        }
    }

    @EmbeddedId
    private Id id;

    protected CourseTeacher() {
    }

    public CourseTeacher(UUID courseId, UUID teacherId) {
        this.id = new Id(courseId, teacherId);
    }

    public Id getId() {
        return id;
    }
}
