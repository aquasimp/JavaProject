package com.xnacro.hazri.data.repo;

import com.xnacro.hazri.data.remote.HazriApiService;
import com.xnacro.hazri.data.remote.ProblemParser;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.util.AppExecutors;

import java.util.List;
import java.util.function.Supplier;

import retrofit2.Call;
import retrofit2.Response;

/**
 * Repository serving student live sessions, timetable, challenge/marking, and attendance analytics.
 */
public final class StudentRepository {

    private final Supplier<HazriApiService> apiSupplier;
    private final AppExecutors executors;

    public StudentRepository(Supplier<HazriApiService> apiSupplier, AppExecutors executors) {
        this.apiSupplier = apiSupplier;
        this.executors = executors;
    }

    public void getActiveSessions(ApiResult.Callback<List<AttendanceSessionDtos.ActiveStudentSessionResponse>> cb) {
        enqueue(() -> apiSupplier.get().activeStudentSessions(), cb);
    }

    public void getMyTimetable(ApiResult.Callback<List<CourseRoomDtos.TimetableSlotResponse>> cb) {
        enqueue(() -> apiSupplier.get().myTimetable(), cb);
    }

    public void getStudentReport(ApiResult.Callback<AttendanceSessionDtos.StudentReportResponse> cb) {
        enqueue(() -> apiSupplier.get().studentReport(), cb);
    }

    public void getBunkCalculator(String courseId, ApiResult.Callback<AttendanceSessionDtos.BunkCalculatorResponse> cb) {
        enqueue(() -> apiSupplier.get().bunkCalculator(courseId), cb);
    }

    public void requestChallenge(String sessionId, ApiResult.Callback<AttendanceSessionDtos.AttendanceChallengeResponse> cb) {
        enqueue(() -> apiSupplier.get().requestAttendanceChallenge(sessionId), cb);
    }

    public void submitAttendance(
            String sessionId,
            AttendanceSessionDtos.SignedEnvelopeRequest envelope,
            ApiResult.Callback<AttendanceSessionDtos.MarkAttendanceResponse> cb
    ) {
        executors.io().execute(() -> {
            try {
                Response<AttendanceSessionDtos.MarkAttendanceResponse> resp =
                        apiSupplier.get().submitAttendance(sessionId, envelope).execute();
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
