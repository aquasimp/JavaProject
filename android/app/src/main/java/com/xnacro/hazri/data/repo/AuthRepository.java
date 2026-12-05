package com.xnacro.hazri.data.repo;

import com.xnacro.hazri.data.remote.HazriApiService;
import com.xnacro.hazri.data.remote.ProblemParser;
import com.xnacro.hazri.data.remote.dto.AuthDtos;
import com.xnacro.hazri.security.KeystoreManager;
import com.xnacro.hazri.security.TokenStore;
import com.xnacro.hazri.util.AppExecutors;

import java.util.function.Supplier;

import retrofit2.Response;

/**
 * Repository managing student activation, sign-in, and sign-out backed by encrypted {@link TokenStore}.
 */
public final class AuthRepository {

    private final Supplier<HazriApiService> apiSupplier;
    private final TokenStore tokenStore;
    private final KeystoreManager keystoreManager;
    private final AppExecutors executors;

    public AuthRepository(
            Supplier<HazriApiService> apiSupplier,
            TokenStore tokenStore,
            KeystoreManager keystoreManager,
            AppExecutors executors
    ) {
        this.apiSupplier = apiSupplier;
        this.tokenStore = tokenStore;
        this.keystoreManager = keystoreManager;
        this.executors = executors;
    }

    public void activate(String rollNo, String activationCode, String newPassword, ApiResult.Callback<AuthDtos.AuthResponse> cb) {
        executors.io().execute(() -> {
            try {
                Response<AuthDtos.AuthResponse> resp = apiSupplier.get()
                        .activate(new AuthDtos.ActivateRequest(rollNo.trim(), activationCode.trim(), newPassword))
                        .execute();
                if (resp.isSuccessful() && resp.body() != null) {
                    tokenStore.saveAuth(resp.body());
                    postResult(cb, ApiResult.ok(resp.body()));
                } else {
                    ProblemParser.ProblemInfo p = ProblemParser.parse(resp);
                    postResult(cb, ApiResult.fail(p.code, p.detail));
                }
            } catch (Exception ex) {
                postResult(cb, ApiResult.fail("NETWORK_ERROR", ex.getMessage()));
            }
        });
    }

    public void login(String identifier, String password, ApiResult.Callback<AuthDtos.AuthResponse> cb) {
        executors.io().execute(() -> {
            try {
                String localKeyId = keystoreManager.getLocalKeyId();
                Response<AuthDtos.AuthResponse> resp = apiSupplier.get()
                        .login(new AuthDtos.LoginRequest(identifier.trim(), password, localKeyId))
                        .execute();
                if (resp.isSuccessful() && resp.body() != null) {
                    tokenStore.saveAuth(resp.body());
                    postResult(cb, ApiResult.ok(resp.body()));
                } else {
                    ProblemParser.ProblemInfo p = ProblemParser.parse(resp);
                    postResult(cb, ApiResult.fail(p.code, p.detail));
                }
            } catch (Exception ex) {
                postResult(cb, ApiResult.fail("NETWORK_ERROR", ex.getMessage()));
            }
        });
    }

    public void logout(Runnable onComplete) {
        executors.io().execute(() -> {
            String refresh = tokenStore.getRefreshToken();
            if (refresh != null && !refresh.isEmpty()) {
                try {
                    apiSupplier.get().logout(new AuthDtos.LogoutRequest(refresh)).execute();
                } catch (Exception ignored) {
                    // Best-effort server revocation; always clear local tokens.
                }
            }
            tokenStore.clearAuth();
            executors.main().execute(onComplete);
        });
    }

    private <T> void postResult(ApiResult.Callback<T> cb, ApiResult<T> result) {
        executors.main().execute(() -> cb.onResult(result));
    }
}
