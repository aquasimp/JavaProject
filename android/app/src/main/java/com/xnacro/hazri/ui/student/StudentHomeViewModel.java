package com.xnacro.hazri.ui.student;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.security.TokenStore;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ViewModel aggregating live open sessions, today's timetable, and student course standings (§10.2).
 */
public class StudentHomeViewModel extends AndroidViewModel {

    public static final class UiState {
        public final String greetingName;
        public final List<AttendanceSessionDtos.ActiveStudentSessionResponse> liveSessions;
        public final List<CourseRoomDtos.TimetableSlotResponse> todaySlots;
        public final List<CourseRoomDtos.TimetableSlotResponse> weeklySlots;
        public final List<AttendanceSessionDtos.StudentCourseSummary> courses;
        public final String errorMessage;

        public UiState(
                String greetingName,
                List<AttendanceSessionDtos.ActiveStudentSessionResponse> liveSessions,
                List<CourseRoomDtos.TimetableSlotResponse> todaySlots,
                List<CourseRoomDtos.TimetableSlotResponse> weeklySlots,
                List<AttendanceSessionDtos.StudentCourseSummary> courses,
                String errorMessage
        ) {
            this.greetingName = greetingName;
            this.liveSessions = liveSessions;
            this.todaySlots = todaySlots;
            this.weeklySlots = weeklySlots;
            this.courses = courses;
            this.errorMessage = errorMessage;
        }
    }

    private final AppContainer container;
    private final MutableLiveData<Boolean> refreshing = new MutableLiveData<>(false);
    private final MutableLiveData<UiState> uiState = new MutableLiveData<>();

    public StudentHomeViewModel(@NonNull Application application) {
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
        String name = session != null && session.fullName != null ? session.fullName : "Student";

        final List<AttendanceSessionDtos.ActiveStudentSessionResponse>[] liveBox = new List[]{Collections.emptyList()};
        final List<CourseRoomDtos.TimetableSlotResponse>[] timetableBox = new List[]{Collections.emptyList()};
        final List<CourseRoomDtos.TimetableSlotResponse>[] weeklyBox = new List[]{Collections.emptyList()};
        final List<AttendanceSessionDtos.StudentCourseSummary>[] coursesBox = new List[]{Collections.emptyList()};
        final String[] errBox = {null};

        AtomicInteger remaining = new AtomicInteger(3);
        Runnable finishOne = () -> {
            if (remaining.decrementAndGet() == 0) {
                refreshing.setValue(false);
                uiState.setValue(new UiState(name, liveBox[0], timetableBox[0], weeklyBox[0], coursesBox[0], errBox[0]));
            }
        };

        container.studentRepository.getActiveSessions(res -> {
            if (res.success && res.data != null) {
                liveBox[0] = res.data;
            } else if (errBox[0] == null && res.errorMessage != null) {
                errBox[0] = res.errorMessage;
            }
            finishOne.run();
        });

        container.studentRepository.getMyTimetable(res -> {
            if (res.success && res.data != null) {
                String today = LocalDate.now().getDayOfWeek().name();
                List<CourseRoomDtos.TimetableSlotResponse> filtered = new ArrayList<>();
                for (CourseRoomDtos.TimetableSlotResponse slot : res.data) {
                    if (slot.dayOfWeek != null && today.equalsIgnoreCase(slot.dayOfWeek.trim())) {
                        filtered.add(slot);
                    }
                }
                timetableBox[0] = filtered;
                weeklyBox[0] = res.data;
            }
            finishOne.run();
        });

        container.studentRepository.getStudentReport(res -> {
            if (res.success && res.data != null && res.data.courses != null) {
                coursesBox[0] = res.data.courses;
            }
            finishOne.run();
        });
    }
}
