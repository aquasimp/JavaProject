package com.xnacro.hazri.ui.teacher;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.data.repo.ApiResult;
import com.xnacro.hazri.security.TokenStore;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ViewModel aggregating teacher courses, today's timetable, pending device requests,
 * and currently active attendance sessions (§10.3).
 */
public class TeacherHomeViewModel extends AndroidViewModel {

    public static final class OpenCourseSession {
        public final CourseRoomDtos.CourseResponse course;
        public final AttendanceSessionDtos.TeacherSessionResponse session;

        public OpenCourseSession(
                CourseRoomDtos.CourseResponse course,
                AttendanceSessionDtos.TeacherSessionResponse session
        ) {
            this.course = course;
            this.session = session;
        }
    }

    public static final class UiState {
        public final String greetingName;
        public final List<CourseRoomDtos.CourseResponse> courses;
        public final List<CourseRoomDtos.TimetableSlotResponse> todaySlots;
        public final List<OpenCourseSession> openSessions;
        public final int pendingDeviceCount;
        public final String errorMessage;

        public UiState(
                String greetingName,
                List<CourseRoomDtos.CourseResponse> courses,
                List<CourseRoomDtos.TimetableSlotResponse> todaySlots,
                List<OpenCourseSession> openSessions,
                int pendingDeviceCount,
                String errorMessage
        ) {
            this.greetingName = greetingName;
            this.courses = courses;
            this.todaySlots = todaySlots;
            this.openSessions = openSessions;
            this.pendingDeviceCount = pendingDeviceCount;
            this.errorMessage = errorMessage;
        }
    }

    private final AppContainer container;
    private final MutableLiveData<Boolean> refreshing = new MutableLiveData<>(false);
    private final MutableLiveData<UiState> uiState = new MutableLiveData<>();

    public TeacherHomeViewModel(@NonNull Application application) {
        super(application);
        this.container = ((HazriApp) application).container();
    }

    public LiveData<Boolean> getRefreshing() {
        return refreshing;
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void loadHome() {
        refreshing.setValue(true);
        TokenStore.SessionState session = container.tokenStore.getSession();
        String name = session != null && session.fullName != null ? session.fullName : "Faculty";

        final List<CourseRoomDtos.CourseResponse>[] coursesBox = new List[]{Collections.emptyList()};
        final List<CourseRoomDtos.TimetableSlotResponse>[] timetableBox = new List[]{Collections.emptyList()};
        final int[] pendingCountBox = {0};
        final String[] errBox = {null};

        AtomicInteger remaining = new AtomicInteger(3);
        Runnable afterTopFetch = () -> {
            if (remaining.decrementAndGet() > 0) {
                return;
            }
            List<CourseRoomDtos.CourseResponse> courses = coursesBox[0];
            if (courses.isEmpty()) {
                refreshing.setValue(false);
                uiState.setValue(new UiState(name, courses, timetableBox[0],
                        Collections.emptyList(), pendingCountBox[0], errBox[0]));
                return;
            }
            List<OpenCourseSession> openList = Collections.synchronizedList(new ArrayList<>());
            AtomicInteger sessRem = new AtomicInteger(courses.size());
            for (CourseRoomDtos.CourseResponse c : courses) {
                container.teacherRepository.listCourseSessions(c.id, res -> {
                    if (res.success && res.data != null) {
                        for (AttendanceSessionDtos.TeacherSessionResponse s : res.data) {
                            if ("OPEN".equalsIgnoreCase(s.status)) {
                                openList.add(new OpenCourseSession(c, s));
                            }
                        }
                    }
                    if (sessRem.decrementAndGet() == 0) {
                        refreshing.setValue(false);
                        uiState.setValue(new UiState(name, courses, timetableBox[0],
                                openList, pendingCountBox[0], errBox[0]));
                    }
                });
            }
        };

        container.teacherRepository.listCourses(res -> {
            if (res.success && res.data != null) {
                coursesBox[0] = res.data;
            } else if (errBox[0] == null && res.errorMessage != null) {
                errBox[0] = res.errorMessage;
            }
            afterTopFetch.run();
        });

        container.teacherRepository.getMyTimetable(res -> {
            if (res.success && res.data != null) {
                String today = LocalDate.now().getDayOfWeek().name();
                List<CourseRoomDtos.TimetableSlotResponse> filtered = new ArrayList<>();
                for (CourseRoomDtos.TimetableSlotResponse slot : res.data) {
                    if (slot.dayOfWeek != null && today.equalsIgnoreCase(slot.dayOfWeek.trim())) {
                        filtered.add(slot);
                    }
                }
                timetableBox[0] = filtered;
            }
            afterTopFetch.run();
        });

        container.deviceRepository.listPendingApprovals(res -> {
            if (res.success && res.data != null) {
                pendingCountBox[0] = res.data.size();
            }
            afterTopFetch.run();
        });
    }

    public void createCourse(
            String code,
            String name,
            String term,
            String batchLabel,
            ApiResult.Callback<CourseRoomDtos.CourseResponse> cb
    ) {
        container.teacherRepository.createCourse(
                new CourseRoomDtos.CreateCourseRequest(code, name, term, batchLabel),
                res -> {
                    if (res.success) {
                        loadHome();
                    }
                    cb.onResult(res);
                }
        );
    }
}
