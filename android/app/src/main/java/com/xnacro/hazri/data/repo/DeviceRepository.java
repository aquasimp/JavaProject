package com.xnacro.hazri.data.repo;

import com.xnacro.hazri.data.remote.HazriApiService;
import com.xnacro.hazri.data.remote.ProblemParser;
import com.xnacro.hazri.data.remote.dto.DeviceDtos;
import com.xnacro.hazri.security.AttestationHelper;
import com.xnacro.hazri.security.TokenStore;
import com.xnacro.hazri.util.AppExecutors;

import java.util.List;
import java.util.function.Supplier;

import retrofit2.Response;

/**
 * Repository coordinating Keystore attested device binding and teacher device-change approvals.
 */
public final class DeviceRepository {

    private final Supplier<HazriApiService> apiSupplier;
    private final TokenStore tokenStore;
    private final AttestationHelper attestationHelper;
    private final AppExecutors executors;

    public DeviceRepository(
            Supplier<HazriApiService> apiSupplier,
            TokenStore tokenStore,
            AttestationHelper attestationHelper,
            AppExecutors executors
    ) {
        this.apiSupplier = apiSupplier;
        this.tokenStore = tokenStore;
        this.attestationHelper = attestationHelper;
        this.executors = executors;
    }

    public void fetchMyDevice(ApiResult.Callback<DeviceDtos.DeviceBindingResponse> cb) {
        executors.io().execute(() -> {
            try {
                Response<DeviceDtos.DeviceBindingResponse> resp = apiSupplier.get().myDevice().execute();
                if (resp.isSuccessful() && resp.body() != null) {
                    if (resp.body().trustLevel != null) {
                        tokenStore.saveTrustLevel(resp.body().trustLevel);
                    }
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

    public void bindThisDevice(boolean useCredentialFallback, ApiResult.Callback<DeviceDtos.DeviceBindingResponse> cb) {
        executors.io().execute(() -> {
            try {
                Response<DeviceDtos.DeviceChallengeResponse> chResp = apiSupplier.get().deviceChallenge().execute();
                if (!chResp.isSuccessful() || chResp.body() == null) {
                    ProblemParser.ProblemInfo p = ProblemParser.parse(chResp);
                    post(cb, ApiResult.fail(p.code, p.detail));
                    return;
                }
                DeviceDtos.DeviceChallengeResponse ch = chResp.body();
                DeviceDtos.BindDeviceRequest bindReq = attestationHelper.buildBindRequest(
                        ch.challengeId, ch.nonce, useCredentialFallback);
                Response<DeviceDtos.DeviceBindingResponse> bindResp = apiSupplier.get().bindDevice(bindReq).execute();
                if (bindResp.isSuccessful() && bindResp.body() != null) {
                    DeviceDtos.DeviceBindingResponse body = bindResp.body();
                    if (body.trustLevel != null) {
                        tokenStore.saveTrustLevel(body.trustLevel);
                    }
                    if (body.auth != null) {
                        tokenStore.saveAuth(body.auth);
                    }
                    post(cb, ApiResult.ok(body));
                } else {
                    ProblemParser.ProblemInfo p = ProblemParser.parse(bindResp);
                    post(cb, ApiResult.fail(p.code, p.detail));
                }
            } catch (Exception ex) {
                post(cb, ApiResult.fail("ATTESTATION_ERROR", ex.getMessage()));
            }
        });
    }

    public void listPendingApprovals(ApiResult.Callback<List<DeviceDtos.DeviceBindingResponse>> cb) {
        executors.io().execute(() -> {
            try {
                Response<List<DeviceDtos.DeviceBindingResponse>> resp = apiSupplier.get().pendingDevices().execute();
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

    public void decideDevice(String bindingId, boolean approve, ApiResult.Callback<DeviceDtos.DeviceBindingResponse> cb) {
        executors.io().execute(() -> {
            try {
                Response<DeviceDtos.DeviceBindingResponse> resp = approve
                        ? apiSupplier.get().approveDevice(bindingId).execute()
                        : apiSupplier.get().rejectDevice(bindingId).execute();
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

    private <T> void post(ApiResult.Callback<T> cb, ApiResult<T> res) {
        executors.main().execute(() -> cb.onResult(res));
    }
}
