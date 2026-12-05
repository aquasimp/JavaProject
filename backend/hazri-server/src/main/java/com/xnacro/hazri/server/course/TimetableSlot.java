package com.xnacro.hazri.server.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * Weekly timetable slot for a course and optional classroom (§6).
 */
@Entity
@Table(name = "timetable_slots")
public class TimetableSlot {

    @Id
    private UUID id;

    @Column(name = "course_id", nullable = false)
    private UUID courseId;

    @Column(name = "day_of_week", nullable = false, length = 16)
    private String dayOfWeek;

    @Column(name = "start_time", nullable = false, length = 8)
    private String startTime;

    @Column(name = "end_time", nullable = false, length = 8)
    private String endTime;

    @Column(name = "room_id")
    private UUID roomId;

    protected TimetableSlot() {
    }

    public TimetableSlot(UUID id, UUID courseId, String dayOfWeek, String startTime, String endTime, UUID roomId) {
        this.id = Objects.requireNonNull(id);
        this.courseId = Objects.requireNonNull(courseId);
        this.dayOfWeek = Objects.requireNonNull(dayOfWeek);
        this.startTime = Objects.requireNonNull(startTime);
        this.endTime = Objects.requireNonNull(endTime);
        this.roomId = roomId;
    }

    public UUID getId() { return id; }
    public UUID getCourseId() { return courseId; }
    public String getDayOfWeek() { return dayOfWeek; }
    public String getStartTime() { return startTime; }
    public String getEndTime() { return endTime; }
    public UUID getRoomId() { return roomId; }
}
