package com.xnacro.hazri.server.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AttendanceAttemptRepository extends JpaRepository<AttendanceAttempt, UUID> {

    List<AttendanceAttempt> findBySessionIdAndStudentIdOrderByCreatedAtDesc(UUID sessionId, UUID studentId);

    List<AttendanceAttempt> findBySessionIdOrderByCreatedAtDesc(UUID sessionId);

    @Query("""
            SELECT COUNT(DISTINCT a.studentId) FROM AttendanceAttempt a
            WHERE a.ipHash = :ipHash AND a.createdAt >= :since AND a.studentId <> :excludeStudentId
            """)
    long countDistinctOtherStudentsByIpSince(String ipHash, Instant since, UUID excludeStudentId);
}
