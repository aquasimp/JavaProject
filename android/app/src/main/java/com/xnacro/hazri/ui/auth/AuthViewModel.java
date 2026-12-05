package com.xnacro.hazri.ui.auth;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.BuildConfig;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AuthDtos;
import com.xnacro.hazri.data.remote.dto.DeviceDtos;
import com.xnacro.hazri.data.repo.ApiResult;
import com.xnacro.hazri.domain.Validators;

/**
 * ViewModel driving Student account activation, Login, and initial post-auth routing check.
 */
public class AuthViewModel extends AndroidViewModel {

    public enum NextDestination {
        TEACHER_HOME,
        STUDENT_HOME,
        DEVICE_SETUP
    }

    private final AppContainer container;
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);
    private final MutableLiveData<NextDestination> nextDestination = new MutableLiveData<>(null);

    public AuthViewModel(@NonNull Application application) {
        super(application);
        this.container = ((HazriApp) application).container();
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<NextDestination> getNextDestination() {
        return nextDestination;
    }

    public String currentApiBaseUrl() {
        return container.tokenStore.getApiBaseUrl();
    }

    public void login(String identifier, String password, String debugBaseUrl) {
        errorMessage.setValue(null);
        String cleanId = identifier == null ? "" : identifier.trim();
        if (cleanId.isEmpty() || password == null || password.isEmpty()) {
            errorMessage.setValue(getApplication().getString(R.string.err_empty_fields));
            return;
        }
        applyDebugBaseUrlIfNeeded(debugBaseUrl);
        loading.setValue(true);
        container.authRepository.login(cleanId, password, this::handleAuthResponse);
    }

    public void activate(String rollNo, String activationCode, String newPassword, String debugBaseUrl) {
        errorMessage.setValue(null);
        String cleanRoll = rollNo == null ? "" : rollNo.trim();
        String cleanCode = activationCode == null ? "" : activationCode.trim();
        if (cleanRoll.isEmpty() || cleanCode.isEmpty() || newPassword == null || newPassword.isEmpty()) {
            errorMessage.setValue(getApplication().getString(R.string.err_empty_fields));
            return;
        }
        if (!Validators.isValidRollNo(cleanRoll)) {
            errorMessage.setValue(getApplication().getString(R.string.err_invalid_roll));
            return;
        }
        if (!Validators.isValidPassword(newPassword)) {
            errorMessage.setValue(getApplication().getString(R.string.err_password_short));
            return;
        }
        applyDebugBaseUrlIfNeeded(debugBaseUrl);
        loading.setValue(true);
        container.authRepository.activate(cleanRoll, cleanCode, newPassword, this::handleAuthResponse);
    }

    private void applyDebugBaseUrlIfNeeded(String debugBaseUrl) {
        if (!BuildConfig.DEBUG || debugBaseUrl == null) {
            return;
        }
        String trimmed = debugBaseUrl.trim();
        if (!trimmed.isEmpty() && !trimmed.equals(container.tokenStore.getApiBaseUrl())) {
            container.tokenStore.setDebugApiBaseUrl(trimmed);
            container.rebuildApiClient();
        }
    }

    private void handleAuthResponse(ApiResult<AuthDtos.AuthResponse> res) {
        if (!res.success || res.data == null || res.data.user == null) {
            loading.setValue(false);
            errorMessage.setValue(formatAuthError(res.errorCode, res.errorMessage));
            return;
        }
        String role = res.data.user.role;
        if ("TEACHER".equalsIgnoreCase(role) || "ADMIN".equalsIgnoreCase(role)) {
            loading.setValue(false);
            nextDestination.setValue(NextDestination.TEACHER_HOME);
            return;
        }
        container.deviceRepository.fetchMyDevice(devRes -> {
            loading.setValue(false);
            if (devRes.success && devRes.data != null) {
                DeviceDtos.DeviceBindingResponse dev = devRes.data;
                String localKeyId = container.keystoreManager.getLocalKeyId();
                boolean keyMatches = localKeyId != null && localKeyId.equals(dev.keyId);
                if ("ACTIVE".equalsIgnoreCase(dev.status) && keyMatches) {
                    nextDestination.setValue(NextDestination.STUDENT_HOME);
                    return;
                }
            }
            nextDestination.setValue(NextDestination.DEVICE_SETUP);
        });
    }

    private String formatAuthError(String code, String detail) {
        if ("NETWORK_ERROR".equals(code)) {
            return detail != null && !detail.isEmpty() ? detail : "Unable to reach Hazri server.";
        }
        if (detail != null && !detail.isEmpty()) {
            return detail;
        }
        return getApplication().getString(R.string.rc_generic);
    }

    public void consumeDestination() {
        nextDestination.setValue(null);
    }
}
