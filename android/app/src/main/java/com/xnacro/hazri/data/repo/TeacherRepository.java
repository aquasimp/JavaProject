package com.xnacro.hazri.data.repo;

import android.content.Context;

import com.xnacro.hazri.data.remote.HazriApiService;
import com.xnacro.hazri.data.remote.ProblemParser;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.util.AppExecutors;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;

/**
 * Repository powering Teacher courses, rosters, rooms, sessions, ETag live monitor, and file exports (§10.3).
 */
public final class TeacherRepository {

    public static final class LivePollResult {
        public final boolean notModified;
        public final String etag;
        public final AttendanceSessionDtos.LiveMonitorResponse data;

        public LivePollResult(boolean notModified, String etag, AttendanceSessionDtos.LiveMonitorResponse data) {
            this.notModified = notModified;
            this.etag = etag;
            this.data = data;
        }
    }

    private final Supplier<HazriApiService> apiSupplier;
    private final AppExecutors executors;

    public TeacherRepository(Supplier<HazriApiService> apiSupplier, AppExecutors executors) {
        this.apiSupplier = apiSupplier;
        this.executors = executors;
    }

    public void listCourses(ApiResult.Callback<List<CourseRoomDtos.CourseResponse>> cb) {
        enqueue(() -> apiSupplier.get().listCourses(), cb);
    }

    public void createCourse(CourseRoomDtos.CreateCourseRequest req, ApiResult.Callback<CourseRoomDtos.CourseResponse> cb) {
        enqueue(() -> apiSupplier.get().createCourse(req), cb);
    }

    public void getRoster(String courseId, ApiResult.Callback<List<CourseRoomDtos.RosterEntryResponse>> cb) {
        enqueue(() -> apiSupplier.get().getRoster(courseId), cb);
    }

    public void addStudent(String courseId, CourseRoomDtos.AddStudentRequest req, ApiResult.Callback<CourseRoomDtos.AddStudentResponse> cb) {
        enqueue(() -> apiSupplier.get().addStudent(courseId, req), cb);
    }

    public void importRosterCsv(String courseId, String csv, ApiResult.Callback<CourseRoomDtos.RosterImportResponse> cb) {
        enqueue(() -> apiSupplier.get().importRosterJson(courseId, new CourseRoomDtos.ImportRosterJsonRequest(csv)), cb);
    }

    public void listCourseSessions(String courseId, ApiResult.Callback<List<AttendanceSessionDtos.TeacherSessionResponse>> cb) {
        enqueue(() -> apiSupplier.get().listCourseSessions(courseId), cb);
    }

    public void getMyTimetable(ApiResult.Callback<List<CourseRoomDtos.TimetableSlotResponse>> cb) {
        enqueue(() -> apiSupplier.get().myTimetable(), cb);
    }

    public void addTimetableSlot(
            String courseId,
            CourseRoomDtos.CreateTimetableSlotRequest req,
            ApiResult.Callback<CourseRoomDtos.TimetableSlotResponse> cb
    ) {
        enqueue(() -> apiSupplier.get().addTimetableSlot(courseId, req), cb);
    }

    public void listRooms(ApiResult.Callback<List<CourseRoomDtos.RoomResponse>> cb) {
        enqueue(() -> apiSupplier.get().listRooms(), cb);
    }

    public void createRoom(CourseRoomDtos.CreateRoomRequest req, ApiResult.Callback<CourseRoomDtos.RoomResponse> cb) {
        enqueue(() -> apiSupplier.get().createRoom(req), cb);
    }

    public void calibrateRoom(String roomId, CourseRoomDtos.CalibrateRoomRequest req, ApiResult.Callback<CourseRoomDtos.RoomResponse> cb) {
        enqueue(() -> apiSupplier.get().calibrateRoom(roomId, req), cb);
    }

    public void openSession(AttendanceSessionDtos.OpenSessionRequest req, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        enqueue(() -> apiSupplier.get().openSession(req), cb);
    }

    public void getLiveSecrets(String sessionId, ApiResult.Callback<AttendanceSessionDtos.LiveSecretsResponse> cb) {
        enqueue(() -> apiSupplier.get().getLiveSecrets(sessionId), cb);
    }

    public void pollLiveMonitor(String sessionId, String currentEtag, ApiResult.Callback<LivePollResult> cb) {
        executors.io().execute(() -> {
            try {
                Response<AttendanceSessionDtos.LiveMonitorResponse> resp =
                        apiSupplier.get().getLiveMonitor(sessionId, currentEtag).execute();
                if (resp.code() == 304) {
                    post(cb, ApiResult.ok(new LivePollResult(true, currentEtag, null)));
                } else if (resp.isSuccessful() && resp.body() != null) {
                    String nextEtag = resp.headers().get("ETag");
                    post(cb, ApiResult.ok(new LivePollResult(false, nextEtag, resp.body())));
                } else {
                    ProblemParser.ProblemInfo p = ProblemParser.parse(resp);
                    post(cb, ApiResult.fail(p.code, p.detail));
                }
            } catch (Exception ex) {
                post(cb, ApiResult.fail("NETWORK_ERROR", ex.getMessage()));
            }
        });
    }

    public void closeSession(String sessionId, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        enqueue(() -> apiSupplier.get().closeSession(sessionId), cb);
    }

    public void extendSession(String sessionId, int extraMinutes, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        enqueue(() -> apiSupplier.get().extendSession(sessionId, new AttendanceSessionDtos.ExtendSessionRequest(extraMinutes)), cb);
    }

    public void cancelSession(String sessionId, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        enqueue(() -> apiSupplier.get().cancelSession(sessionId), cb);
    }

    public void regenerateStaticOtp(String sessionId, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        enqueue(() -> apiSupplier.get().regenerateStaticOtp(sessionId), cb);
    }

    public void reviewPending(
            String sessionId,
            String studentId,
            boolean approve,
            String finalStatus,
            String note,
            ApiResult.Callback<AttendanceSessionDtos.LiveStudentRow> cb
    ) {
        enqueue(() -> apiSupplier.get().reviewPending(
                sessionId, studentId, new AttendanceSessionDtos.ReviewRequest(approve, finalStatus, note)), cb);
    }

    public void overrideAttendance(
            String sessionId,
            String studentId,
            String status,
            String reason,
            ApiResult.Callback<AttendanceSessionDtos.LiveStudentRow> cb
    ) {
        enqueue(() -> apiSupplier.get().overrideAttendance(
                sessionId, studentId, new AttendanceSessionDtos.OverrideRequest(status, reason)), cb);
    }

    public void getCourseSummary(String courseId, ApiResult.Callback<AttendanceSessionDtos.CourseSummaryResponse> cb) {
        enqueue(() -> apiSupplier.get().courseSummary(courseId), cb);
    }

    public void exportCourseReportToCache(
            Context context,
            String courseId,
            String format,
            ApiResult.Callback<File> cb
    ) {
        Context appCtx = context.getApplicationContext();
        executors.io().execute(() -> {
            try {
                Response<ResponseBody> resp = apiSupplier.get().exportCourseReport(courseId, format).execute();
                if (!resp.isSuccessful() || resp.body() == null) {
                    ProblemParser.ProblemInfo p = ProblemParser.parse(resp);
                    post(cb, ApiResult.fail(p.code, p.detail));
                    return;
                }
                File exportDir = new File(appCtx.getCacheDir(), "exports");
                if (!exportDir.exists() && !exportDir.mkdirs()) {
                    post(cb, ApiResult.fail("EXPORT_ERROR", "Unable to create export cache folder"));
                    return;
                }
                String safeExt = format.toLowerCase(Locale.ROOT);
                File outFile = new File(exportDir, "hazri-" + courseId + "." + safeExt);
                try (InputStream in = resp.body().byteStream();
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        out.write(buf, 0, read);
                    }
                }
                post(cb, ApiResult.ok(outFile));
            } catch (Exception ex) {
                post(cb, ApiResult.fail("EXPORT_ERROR", ex.getMessage()));
            }
        });
    }

    private <T> void enqueue(Supplier<Call<T>> callSupplier, ApiResult.Callback<T> cb) {
        executors.io().execute(() -> {
            try {
                Response<T> resp = callSupplier.get().execute();
                if (resp.isSuccessful() && resp.body() != null) {
                    post(cb, ApiResult.ok(resp.body()));
                } else {
                    ProblemParser.ProblemInfo p = ProblemParser.parse(resp);
                    post(cb, ApiResult.fail(p.code, p.detail));
                }
            } catch (Exception ex) {
                post(cb, ApiResult.fail("NETWORK_ERROR", ex.getMessage()));
            }
        });
    }

    private <T> void post(ApiResult.Callback<T> cb, ApiResult<T> result) {
        executors.main().execute(() -> cb.onResult(result));
    }
}
