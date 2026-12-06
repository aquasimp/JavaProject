package com.xnacro.hazri.ui.auth;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.DeviceDtos;
import com.xnacro.hazri.security.AttestationHelper;

/**
 * ViewModel managing Keystore attested device readiness check, binding, and pending approval status.
 */
public class DeviceSetupViewModel extends AndroidViewModel {

    public static final class UiState {
        public final AttestationHelper.DeviceSecurityReadiness readiness;
        public final boolean hasLocalKey;
        public final boolean localKeyMatchesServer;
        public final DeviceDtos.DeviceBindingResponse serverBinding;
        public final boolean demoMode;

        public UiState(
                AttestationHelper.DeviceSecurityReadiness readiness,
                boolean hasLocalKey,
                boolean localKeyMatchesServer,
                DeviceDtos.DeviceBindingResponse serverBinding,
                boolean demoMode
        ) {
            this.readiness = readiness;
            this.hasLocalKey = hasLocalKey;
            this.localKeyMatchesServer = localKeyMatchesServer;
            this.serverBinding = serverBinding;
            this.demoMode = demoMode;
        }

        public boolean isReadyToContinue() {
            return serverBinding != null
                    && "ACTIVE".equalsIgnoreCase(serverBinding.status)
                    && hasLocalKey
                    && localKeyMatchesServer;
        }
    }

    private final AppContainer container;
    private final MutableLiveData<UiState> uiState = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private DeviceDtos.DeviceBindingResponse lastBinding;

    public DeviceSetupViewModel(@NonNull Application application) {
        super(application);
        this.container = ((HazriApp) application).container();
        emitLocalState();
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public void refreshStatus() {
        errorMessage.setValue(null);
        loading.setValue(true);
        emitLocalState();
        container.deviceRepository.fetchMyDevice(res -> {
            loading.setValue(false);
            if (res.success && res.data != null) {
                lastBinding = "NONE".equalsIgnoreCase(res.data.status) ? null : res.data;
            } else if (!"DEVICE_NOT_BOUND".equals(res.errorCode) && !"NOT_FOUND".equals(res.errorCode)) {
                errorMessage.setValue(res.errorMessage != null ? res.errorMessage : getApplication().getString(R.string.rc_generic));
            } else {
                lastBinding = null;
            }
            emitLocalState();
        });
    }

    public void bindThisDevice() {
        errorMessage.setValue(null);
        AttestationHelper.DeviceSecurityReadiness readiness = container.attestationHelper.checkReadiness();
        if (!readiness.screenLockSecure) {
            errorMessage.setValue(getApplication().getString(R.string.fix_biometric_message));
            emitLocalState();
            return;
        }
        boolean useFallback = readiness.credentialFallbackOnly;
        loading.setValue(true);
        container.deviceRepository.bindThisDevice(useFallback, res -> {
            loading.setValue(false);
            if (res.success && res.data != null) {
                lastBinding = res.data;
            } else {
                errorMessage.setValue(res.errorMessage != null ? res.errorMessage : getApplication().getString(R.string.rc_attestation_failed));
            }
            emitLocalState();
        });
    }

    public void logout(Runnable onDone) {
        container.authRepository.logout(onDone);
    }

    private void emitLocalState() {
        AttestationHelper.DeviceSecurityReadiness readiness = container.attestationHelper.checkReadiness();
        boolean hasLocal = container.keystoreManager.hasLocalKey();
        String localKeyId = container.keystoreManager.getLocalKeyId();
        boolean matches = lastBinding != null && localKeyId != null && localKeyId.equals(lastBinding.keyId);
        uiState.setValue(new UiState(
                readiness,
                hasLocal,
                matches,
                lastBinding,
                container.tokenStore.isDemoSecurityMode()
        ));
    }
}
