package com.xnacro.hazri.ui.student;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;

/**
 * ViewModel supplying course-wise attendance standings, history, and interactive bunk calculations (§10.2).
 */
public class StudentAttendanceViewModel extends AndroidViewModel {

    private final AppContainer container;
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<AttendanceSessionDtos.StudentReportResponse> report = new MutableLiveData<>();

    public StudentAttendanceViewModel(@NonNull Application application) {
        super(application);
        this.container = ((HazriApp) application).container();
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<AttendanceSessionDtos.StudentReportResponse> getReport() {
        return report;
    }

    public void loadReport() {
        loading.setValue(true);
        container.studentRepository.getStudentReport(res -> {
            loading.setValue(false);
            if (res.success && res.data != null) {
                report.setValue(res.data);
            }
        });
    }
}
