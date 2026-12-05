package com.xnacro.hazri.server.course;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.room.Room;
import com.xnacro.hazri.server.room.RoomRepository;
import com.xnacro.hazri.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Weekly timetable discovery and course slot management endpoints (§4, §6).
 */
@RestController
@RequestMapping("/api/v1")
public class TimetableController {

    public record CreateSlotRequest(
            @NotBlank String dayOfWeek,
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}") String startTime,
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}") String endTime,
            UUID roomId
    ) {
    }

    public record TimetableSlotResponse(
            UUID id,
            UUID courseId,
            String courseCode,
            String courseName,
            String dayOfWeek,
            String startTime,
            String endTime,
            UUID roomId,
            String roomName
    ) {
    }

    private final TimetableSlotRepository slotRepository;
    private final CourseRepository courseRepository;
    private final CourseService courseService;
    private final RoomRepository roomRepository;

    public TimetableController(
            TimetableSlotRepository slotRepository,
            CourseRepository courseRepository,
            CourseService courseService,
            RoomRepository roomRepository
    ) {
        this.slotRepository = slotRepository;
        this.courseRepository = courseRepository;
        this.courseService = courseService;
        this.roomRepository = roomRepository;
    }

    @GetMapping("/timetable/me")
    public List<TimetableSlotResponse> myTimetable(Authentication authentication) {
        AuthenticatedUser principal = AuthenticatedUser.from(authentication);
        List<Course> courses = switch (principal.role()) {
            case TEACHER -> courseRepository.findForTeacher(principal.userId());
            case STUDENT -> courseRepository.findForStudent(principal.userId());
            case ADMIN -> courseRepository.findAll();
        };
        if (courses.isEmpty()) {
            return List.of();
        }
        Map<UUID, Course> courseMap = new HashMap<>();
        courses.forEach(c -> courseMap.put(c.getId(), c));

        Map<UUID, Room> roomMap = new HashMap<>();
        roomRepository.findAll().forEach(r -> roomMap.put(r.getId(), r));

        return slotRepository.findByCourseIdInOrderByStartTimeAsc(List.copyOf(courseMap.keySet())).stream()
                .map(slot -> {
                    Course c = courseMap.get(slot.getCourseId());
                    Room r = slot.getRoomId() == null ? null : roomMap.get(slot.getRoomId());
                    return new TimetableSlotResponse(
                            slot.getId(),
                            slot.getCourseId(),
                            c != null ? c.getCode() : "",
                            c != null ? c.getName() : "",
                            slot.getDayOfWeek(),
                            slot.getStartTime(),
                            slot.getEndTime(),
                            slot.getRoomId(),
                            r != null ? r.getName() : null
                    );
                })
                .toList();
    }

    @PostMapping("/courses/{courseId}/timetable")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public TimetableSlotResponse addSlot(
            @PathVariable UUID courseId,
            @Valid @RequestBody CreateSlotRequest request,
            Authentication authentication
    ) {
        AuthenticatedUser principal = AuthenticatedUser.from(authentication);
        if (principal.role() == UserRole.STUDENT) {
            throw new AuthorizationException("Students cannot edit timetable slots");
        }
        Course course = courseService.requireTeacherOwnsCourse(courseId, principal);
        DayOfWeek day;
        try {
            day = DayOfWeek.valueOf(request.dayOfWeek().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("dayOfWeek must be a valid DayOfWeek (e.g., MONDAY)");
        }
        Room room = request.roomId() == null ? null : roomRepository.findById(request.roomId()).orElse(null);
        TimetableSlot slot = slotRepository.save(new TimetableSlot(
                UUID.randomUUID(), course.getId(), day.name(), request.startTime(), request.endTime(),
                room != null ? room.getId() : null
        ));
        return new TimetableSlotResponse(
                slot.getId(), course.getId(), course.getCode(), course.getName(),
                slot.getDayOfWeek(), slot.getStartTime(), slot.getEndTime(),
                slot.getRoomId(), room != null ? room.getName() : null
        );
    }
}
