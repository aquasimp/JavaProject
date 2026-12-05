package com.xnacro.hazri.data.remote;

import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.AuthDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.data.remote.dto.DeviceDtos;

import java.util.List;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

/**
 * Retrofit contract matching the backend {@code /api/v1} REST endpoints (§7).
 */
public interface HazriApiService {

    @POST("auth/activate")
    Call<AuthDtos.AuthResponse> activate(@Body AuthDtos.ActivateRequest request);

    @POST("auth/login")
    Call<AuthDtos.AuthResponse> login(@Body AuthDtos.LoginRequest request);

    @POST("auth/refresh")
    Call<AuthDtos.AuthResponse> refresh(@Body AuthDtos.RefreshRequest request);

    @POST("auth/logout")
    Call<Void> logout(@Body AuthDtos.LogoutRequest request);

    @GET("me")
    Call<AuthDtos.UserProfile> me();

    @POST("devices/challenge")
    Call<DeviceDtos.DeviceChallengeResponse> deviceChallenge();

    @POST("devices/bind")
    Call<DeviceDtos.DeviceBindingResponse> bindDevice(@Body DeviceDtos.BindDeviceRequest request);

    @GET("devices/me")
    Call<DeviceDtos.DeviceBindingResponse> myDevice();

    @GET("devices/pending")
    Call<List<DeviceDtos.DeviceBindingResponse>> pendingDevices();

    @POST("devices/{id}/approve")
    Call<DeviceDtos.DeviceBindingResponse> approveDevice(@Path("id") String id);

    @POST("devices/{id}/reject")
    Call<DeviceDtos.DeviceBindingResponse> rejectDevice(@Path("id") String id);

    @GET("courses")
    Call<List<CourseRoomDtos.CourseResponse>> listCourses();

    @POST("courses")
    Call<CourseRoomDtos.CourseResponse> createCourse(@Body CourseRoomDtos.CreateCourseRequest request);

    @GET("courses/{id}/roster")
    Call<List<CourseRoomDtos.RosterEntryResponse>> getRoster(@Path("id") String courseId);

    @POST("courses/{id}/students")
    Call<CourseRoomDtos.AddStudentResponse> addStudent(
            @Path("id") String courseId,
            @Body CourseRoomDtos.AddStudentRequest request
    );

    @POST("courses/{id}/roster/import")
    Call<CourseRoomDtos.RosterImportResponse> importRosterJson(
            @Path("id") String courseId,
            @Body CourseRoomDtos.ImportRosterJsonRequest request
    );

    @GET("courses/{id}/sessions")
    Call<List<AttendanceSessionDtos.TeacherSessionResponse>> listCourseSessions(@Path("id") String courseId);

    @GET("timetable/me")
    Call<List<CourseRoomDtos.TimetableSlotResponse>> myTimetable();

    @POST("courses/{id}/timetable")
    Call<CourseRoomDtos.TimetableSlotResponse> addTimetableSlot(
            @Path("id") String courseId,
            @Body CourseRoomDtos.CreateTimetableSlotRequest request
    );

    @GET("rooms")
    Call<List<CourseRoomDtos.RoomResponse>> listRooms();

    @POST("rooms")
    Call<CourseRoomDtos.RoomResponse> createRoom(@Body CourseRoomDtos.CreateRoomRequest request);

    @POST("rooms/{id}/calibrate")
    Call<CourseRoomDtos.RoomResponse> calibrateRoom(
            @Path("id") String roomId,
            @Body CourseRoomDtos.CalibrateRoomRequest request
    );

    @POST("sessions")
    Call<AttendanceSessionDtos.TeacherSessionResponse> openSession(@Body AttendanceSessionDtos.OpenSessionRequest request);

    @GET("sessions/{id}")
    Call<AttendanceSessionDtos.TeacherSessionResponse> getSession(@Path("id") String sessionId);

    @GET("sessions/{id}/live-secrets")
    Call<AttendanceSessionDtos.LiveSecretsResponse> getLiveSecrets(@Path("id") String sessionId);

    @GET("sessions/{id}/live")
    Call<AttendanceSessionDtos.LiveMonitorResponse> getLiveMonitor(
            @Path("id") String sessionId,
            @Header("If-None-Match") String ifNoneMatch
    );

    @POST("sessions/{id}/close")
    Call<AttendanceSessionDtos.TeacherSessionResponse> closeSession(@Path("id") String sessionId);

    @POST("sessions/{id}/extend")
    Call<AttendanceSessionDtos.TeacherSessionResponse> extendSession(
            @Path("id") String sessionId,
            @Body AttendanceSessionDtos.ExtendSessionRequest request
    );

    @POST("sessions/{id}/cancel")
    Call<AttendanceSessionDtos.TeacherSessionResponse> cancelSession(@Path("id") String sessionId);

    @POST("sessions/{id}/regenerate-static")
    Call<AttendanceSessionDtos.TeacherSessionResponse> regenerateStaticOtp(@Path("id") String sessionId);

    @POST("sessions/{id}/records/{studentId}/review")
    Call<AttendanceSessionDtos.LiveStudentRow> reviewPending(
            @Path("id") String sessionId,
            @Path("studentId") String studentId,
            @Body AttendanceSessionDtos.ReviewRequest request
    );

    @POST("sessions/{id}/records/{studentId}/override")
    Call<AttendanceSessionDtos.LiveStudentRow> overrideAttendance(
            @Path("id") String sessionId,
            @Path("studentId") String studentId,
            @Body AttendanceSessionDtos.OverrideRequest request
    );

    @GET("sessions/active")
    Call<List<AttendanceSessionDtos.ActiveStudentSessionResponse>> activeStudentSessions();

    @POST("sessions/{id}/attendance/challenge")
    Call<AttendanceSessionDtos.AttendanceChallengeResponse> requestAttendanceChallenge(@Path("id") String sessionId);

    @POST("sessions/{id}/attendance")
    Call<AttendanceSessionDtos.MarkAttendanceResponse> submitAttendance(
            @Path("id") String sessionId,
            @Body AttendanceSessionDtos.SignedEnvelopeRequest envelope
    );

    @GET("reports/students/me")
    Call<AttendanceSessionDtos.StudentReportResponse> studentReport();

    @GET("reports/students/me/bunk-calculator")
    Call<AttendanceSessionDtos.BunkCalculatorResponse> bunkCalculator(@Query("courseId") String courseId);

    @GET("reports/courses/{id}/summary")
    Call<AttendanceSessionDtos.CourseSummaryResponse> courseSummary(@Path("id") String courseId);

    @GET("reports/courses/{id}/defaulters")
    Call<List<AttendanceSessionDtos.CourseStudentStat>> defaulters(
            @Path("id") String courseId,
            @Query("threshold") Integer threshold
    );

    @GET("reports/courses/{id}/export")
    Call<ResponseBody> exportCourseReport(
            @Path("id") String courseId,
            @Query("format") String format
    );
}
