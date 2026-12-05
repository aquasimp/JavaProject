package com.xnacro.hazri.server.course;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TimetableSlotRepository extends JpaRepository<TimetableSlot, UUID> {

    List<TimetableSlot> findByCourseIdOrderByDayOfWeekAscStartTimeAsc(UUID courseId);

    List<TimetableSlot> findByCourseIdInOrderByStartTimeAsc(List<UUID> courseIds);
}
