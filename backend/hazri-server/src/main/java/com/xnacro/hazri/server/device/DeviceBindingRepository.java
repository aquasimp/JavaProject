package com.xnacro.hazri.server.device;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceBindingRepository extends JpaRepository<DeviceBinding, UUID> {

    Optional<DeviceBinding> findFirstByStudentIdAndStatusOrderByBoundAtDesc(UUID studentId, DeviceBindingStatus status);

    Optional<DeviceBinding> findTopByStudentIdOrderByBoundAtDesc(UUID studentId);

    List<DeviceBinding> findByStudentIdAndStatus(UUID studentId, DeviceBindingStatus status);

    List<DeviceBinding> findByStatusOrderByBoundAtAsc(DeviceBindingStatus status);

    @Query("""
            SELECT DISTINCT b FROM DeviceBinding b
            JOIN Enrollment e ON e.studentId = b.studentId
            JOIN Course c ON c.id = e.courseId
            LEFT JOIN CourseTeacher ct ON ct.id.courseId = c.id
            WHERE b.status = :status
              AND (c.ownerTeacherId = :teacherId OR ct.id.teacherId = :teacherId)
            ORDER BY b.boundAt ASC
            """)
    List<DeviceBinding> findPendingForTeacher(UUID teacherId, DeviceBindingStatus status);
}
