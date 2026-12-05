package com.xnacro.hazri;

import android.content.Context;

import com.xnacro.hazri.data.remote.ApiClientFactory;
import com.xnacro.hazri.data.remote.HazriApiService;
import com.xnacro.hazri.data.repo.AuthRepository;
import com.xnacro.hazri.data.repo.DeviceRepository;
import com.xnacro.hazri.security.AttestationHelper;
import com.xnacro.hazri.security.BiometricSigner;
import com.xnacro.hazri.security.IntegrityChecker;
import com.xnacro.hazri.security.KeystoreManager;
import com.xnacro.hazri.security.TokenStore;
import com.xnacro.hazri.util.AppExecutors;

/**
 * Manual dependency injection container for Hazri Android (no Hilt/Dagger, §10.1).
 */
public final class AppContainer {

    public final AppExecutors executors = new AppExecutors();
    public final TokenStore tokenStore;
    public final KeystoreManager keystoreManager;
    public final AttestationHelper attestationHelper;
    public final BiometricSigner biometricSigner;
    public final IntegrityChecker integrityChecker;

    private volatile HazriApiService apiService;
    private volatile Runnable sessionExpiredCallback;

    public final AuthRepository authRepository;
    public final DeviceRepository deviceRepository;

    public AppContainer(Context context) {
        Context appCtx = context.getApplicationContext();
        this.tokenStore = new TokenStore(appCtx);
        this.keystoreManager = new KeystoreManager();
        this.attestationHelper = new AttestationHelper(appCtx, keystoreManager);
        this.biometricSigner = new BiometricSigner(keystoreManager);
        this.integrityChecker = new IntegrityChecker(appCtx);

        rebuildApiClient();

        this.authRepository = new AuthRepository(this::apiService, tokenStore, keystoreManager, executors);
        this.deviceRepository = new DeviceRepository(this::apiService, tokenStore, attestationHelper, executors);
    }

    public synchronized void rebuildApiClient() {
        this.apiService = ApiClientFactory.create(
                tokenStore,
                null,
                null,
                () -> {
                    Runnable cb = sessionExpiredCallback;
                    if (cb != null) {
                        executors.main().execute(cb);
                    }
                }
        );
    }

    public HazriApiService apiService() {
        return apiService;
    }

    public void setSessionExpiredCallback(Runnable callback) {
        this.sessionExpiredCallback = callback;
    }
}
