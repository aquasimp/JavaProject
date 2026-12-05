package com.xnacro.hazri.server.session;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ClassSessionRepository extends JpaRepository<ClassSession, UUID> {

    List<ClassSession> findByCourseIdOrderByOpenedAtDesc(UUID courseId);

    @Query("""
            SELECT s FROM ClassSession s
            JOIN Enrollment e ON e.courseId = s.courseId
            WHERE e.studentId = :studentId AND s.status = 'OPEN' AND s.closesAt >= :now
            ORDER BY s.openedAt DESC
            """)
    List<ClassSession> findActiveForStudent(UUID studentId, Instant now);

    List<ClassSession> findByStatusAndClosesAtBefore(SessionStatus status, Instant cutoff);
}
