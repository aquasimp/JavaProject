package com.xnacro.hazri.ui.teacher;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.repo.ApiResult;

/**
 * ViewModel driving live session ETag polling, rotating OTP/BLE secrets fetch,
 * pending-review adjudication, and mandatory-reason manual overrides (§10.3).
 */
public class LiveSessionViewModel extends AndroidViewModel {

    private final AppContainer container;
    private final MutableLiveData<Boolean> refreshing = new MutableLiveData<>(false);
    private final MutableLiveData<AttendanceSessionDtos.LiveMonitorResponse> monitor = new MutableLiveData<>();
    private final MutableLiveData<AttendanceSessionDtos.LiveSecretsResponse> secrets = new MutableLiveData<>();
    private final MutableLiveData<String> bleStatus = new MutableLiveData<>("BLE Idle");

    private String currentEtag;
    private String activeBleToken;

    public LiveSessionViewModel(@NonNull Application application) {
        super(application);
        this.container = ((HazriApp) application).container();
    }

    public LiveData<Boolean> getRefreshing() {
        return refreshing;
    }

    public LiveData<AttendanceSessionDtos.LiveMonitorResponse> getMonitor() {
        return monitor;
    }

    public LiveData<AttendanceSessionDtos.LiveSecretsResponse> getSecrets() {
        return secrets;
    }

    public LiveData<String> getBleStatus() {
        return bleStatus;
    }

    public void pollMonitor(String sessionId, boolean forceFresh) {
        refreshing.setValue(true);
        String etagToSend = forceFresh ? null : currentEtag;
        container.teacherRepository.pollLiveMonitor(sessionId, etagToSend, res -> {
            refreshing.setValue(false);
            if (res.success && res.data != null && !res.data.notModified && res.data.data != null) {
                currentEtag = res.data.etag;
                monitor.setValue(res.data.data);
            }
        });
    }

    public void fetchSecrets(String sessionId, boolean advertiseBleIfEnabled) {
        container.teacherRepository.getLiveSecrets(sessionId, res -> {
            if (res.success && res.data != null) {
                secrets.setValue(res.data);
                if (advertiseBleIfEnabled && res.data.bleEnabled && res.data.currentBleToken != null) {
                    if (!res.data.currentBleToken.equals(activeBleToken)) {
                        activeBleToken = res.data.currentBleToken;
                        container.bleAdvertiser.startAdvertising(activeBleToken, (advertising, detail) ->
                                bleStatus.postValue(detail));
                    }
                } else {
                    stopBleAdvertising();
                    if (!res.data.bleEnabled) {
                        bleStatus.setValue("BLE disabled for this session");
                    }
                }
            }
        });
    }

    public void stopBleAdvertising() {
        activeBleToken = null;
        container.bleAdvertiser.stopAdvertising();
    }

    public void closeSession(String sessionId, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        container.teacherRepository.closeSession(sessionId, res -> {
            if (res.success) {
                stopBleAdvertising();
                pollMonitor(sessionId, true);
            }
            cb.onResult(res);
        });
    }

    public void extendSession(String sessionId, int minutes, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        container.teacherRepository.extendSession(sessionId, minutes, res -> {
            if (res.success) {
                pollMonitor(sessionId, true);
            }
            cb.onResult(res);
        });
    }

    public void cancelSession(String sessionId, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        container.teacherRepository.cancelSession(sessionId, res -> {
            if (res.success) {
                stopBleAdvertising();
                pollMonitor(sessionId, true);
            }
            cb.onResult(res);
        });
    }

    public void regenerateStaticOtp(String sessionId, ApiResult.Callback<AttendanceSessionDtos.TeacherSessionResponse> cb) {
        container.teacherRepository.regenerateStaticOtp(sessionId, res -> {
            if (res.success) {
                fetchSecrets(sessionId, true);
                pollMonitor(sessionId, true);
            }
            cb.onResult(res);
        });
    }

    public void reviewPending(
            String sessionId,
            String studentId,
            boolean approve,
            String finalStatus,
            String note,
            ApiResult.Callback<AttendanceSessionDtos.LiveStudentRow> cb
    ) {
        container.teacherRepository.reviewPending(sessionId, studentId, approve, finalStatus, note, res -> {
            if (res.success) {
                pollMonitor(sessionId, true);
            }
            cb.onResult(res);
        });
    }

    public void overrideStatus(
            String sessionId,
            String studentId,
            String status,
            String reason,
            ApiResult.Callback<AttendanceSessionDtos.LiveStudentRow> cb
    ) {
        container.teacherRepository.overrideAttendance(sessionId, studentId, status, reason, res -> {
            if (res.success) {
                pollMonitor(sessionId, true);
            }
            cb.onResult(res);
        });
    }

    @Override
    protected void onCleared() {
        stopBleAdvertising();
        super.onCleared();
    }
}
