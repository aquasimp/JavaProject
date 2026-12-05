package com.xnacro.hazri.server.attendance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, UUID> {

    Optional<AttendanceRecord> findBySessionIdAndStudentId(UUID sessionId, UUID studentId);

    List<AttendanceRecord> findBySessionId(UUID sessionId);

    List<AttendanceRecord> findByStudentIdOrderByMarkedAtDesc(UUID studentId);

    List<AttendanceRecord> findBySessionIdIn(List<UUID> sessionIds);
}
