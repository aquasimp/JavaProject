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

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ViewModel backing Course Detail: roster management, CSV import, activation codes,
 * sessions history, and timetable slot creation (§10.3).
 */
public class TeacherCourseDetailViewModel extends AndroidViewModel {

    public static final class UiState {
        public final List<CourseRoomDtos.RosterEntryResponse> roster;
        public final List<AttendanceSessionDtos.TeacherSessionResponse> sessions;
        public final List<CourseRoomDtos.RoomResponse> rooms;
        public final String errorMessage;

        public UiState(
                List<CourseRoomDtos.RosterEntryResponse> roster,
                List<AttendanceSessionDtos.TeacherSessionResponse> sessions,
                List<CourseRoomDtos.RoomResponse> rooms,
                String errorMessage
        ) {
            this.roster = roster;
            this.sessions = sessions;
            this.rooms = rooms;
            this.errorMessage = errorMessage;
        }
    }

    private final AppContainer container;
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<UiState> uiState = new MutableLiveData<>();

    public TeacherCourseDetailViewModel(@NonNull Application application) {
        super(application);
        this.container = ((HazriApp) application).container();
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void loadCourse(String courseId) {
        loading.setValue(true);
        final List<CourseRoomDtos.RosterEntryResponse>[] rosterBox = new List[]{Collections.emptyList()};
        final List<AttendanceSessionDtos.TeacherSessionResponse>[] sessBox = new List[]{Collections.emptyList()};
        final List<CourseRoomDtos.RoomResponse>[] roomsBox = new List[]{Collections.emptyList()};
        final String[] errBox = {null};

        AtomicInteger rem = new AtomicInteger(3);
        Runnable finish = () -> {
            if (rem.decrementAndGet() == 0) {
                loading.setValue(false);
                uiState.setValue(new UiState(rosterBox[0], sessBox[0], roomsBox[0], errBox[0]));
            }
        };

        container.teacherRepository.getRoster(courseId, res -> {
            if (res.success && res.data != null) {
                rosterBox[0] = res.data;
            } else if (errBox[0] == null) {
                errBox[0] = res.errorMessage;
            }
            finish.run();
        });

        container.teacherRepository.listCourseSessions(courseId, res -> {
            if (res.success && res.data != null) {
                sessBox[0] = res.data;
            }
            finish.run();
        });

        container.teacherRepository.listRooms(res -> {
            if (res.success && res.data != null) {
                roomsBox[0] = res.data;
            }
            finish.run();
        });
    }

    public void addStudent(
            String courseId,
            String rollNo,
            String fullName,
            String email,
            ApiResult.Callback<CourseRoomDtos.AddStudentResponse> cb
    ) {
        container.teacherRepository.addStudent(
                courseId,
                new CourseRoomDtos.AddStudentRequest(rollNo, fullName, email),
                res -> {
                    if (res.success) {
                        loadCourse(courseId);
                    }
                    cb.onResult(res);
                }
        );
    }

    public void importCsv(
            String courseId,
            String csvText,
            ApiResult.Callback<CourseRoomDtos.RosterImportResponse> cb
    ) {
        container.teacherRepository.importRosterCsv(courseId, csvText, res -> {
            if (res.success) {
                loadCourse(courseId);
            }
            cb.onResult(res);
        });
    }

    public void addTimetableSlot(
            String courseId,
            String dayOfWeek,
            String startTime,
            String endTime,
            String roomId,
            ApiResult.Callback<CourseRoomDtos.TimetableSlotResponse> cb
    ) {
        container.teacherRepository.addTimetableSlot(
                courseId,
                new CourseRoomDtos.CreateTimetableSlotRequest(dayOfWeek, startTime, endTime, roomId),
                cb
        );
    }
}
