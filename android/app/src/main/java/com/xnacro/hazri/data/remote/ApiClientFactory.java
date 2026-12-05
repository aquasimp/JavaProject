package com.xnacro.hazri.data.remote;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.xnacro.hazri.BuildConfig;
import com.xnacro.hazri.data.remote.dto.AuthDtos;
import com.xnacro.hazri.security.TokenStore;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import okhttp3.Authenticator;
import okhttp3.CertificatePinner;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Constructs Retrofit + OkHttp clients with auth headers, {@code X-Request-Id} tracing,
 * synchronized refresh-token rotation, optional certificate pinning, and redacted debug logging (§10.5).
 */
public final class ApiClientFactory {

    public interface SessionExpiredListener {
        void onSessionExpired();
    }

    private ApiClientFactory() {
    }

    public static HazriApiService create(
            TokenStore tokenStore,
            String certPinHost,
            String certPinSha256,
            SessionExpiredListener expiredListener
    ) {
        Gson gson = new GsonBuilder().create();
        String baseUrl = tokenStore.getApiBaseUrl();

        OkHttpClient.Builder bareBuilder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS);
        applyOptionalCertPin(bareBuilder, certPinHost, certPinSha256);

        Retrofit refreshRetrofit = new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(bareBuilder.build())
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();
        HazriApiService refreshApi = refreshRetrofit.create(HazriApiService.class);

        OkHttpClient.Builder clientBuilder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .addInterceptor(new RequestIdAndAuthInterceptor(tokenStore))
                .authenticator(new RefreshTokenAuthenticator(tokenStore, refreshApi, expiredListener));

        applyOptionalCertPin(clientBuilder, certPinHost, certPinSha256);

        if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.redactHeader("Authorization");
            // Never log JSON bodies because payloads may carry tokens, OTPs, or coordinates.
            logging.setLevel(HttpLoggingInterceptor.Level.BASIC);
            clientBuilder.addInterceptor(logging);
        }

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(clientBuilder.build())
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();
        return retrofit.create(HazriApiService.class);
    }

    private static void applyOptionalCertPin(OkHttpClient.Builder builder, String host, String sha256Pin) {
        if (host != null && !host.trim().isEmpty() && sha256Pin != null && !sha256Pin.trim().isEmpty()) {
            CertificatePinner pinner = new CertificatePinner.Builder()
                    .add(host.trim(), sha256Pin.trim())
                    .build();
            builder.certificatePinner(pinner);
        }
    }

    private static final class RequestIdAndAuthInterceptor implements Interceptor {
        private final TokenStore tokenStore;

        RequestIdAndAuthInterceptor(TokenStore tokenStore) {
            this.tokenStore = tokenStore;
        }

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request original = chain.request();
            Request.Builder builder = original.newBuilder()
                    .header("X-Request-Id", UUID.randomUUID().toString());
            String token = tokenStore.getAccessToken();
            if (token != null && !token.isEmpty() && original.header("Authorization") == null) {
                builder.header("Authorization", "Bearer " + token);
            }
            return chain.proceed(builder.build());
        }
    }

    private static final class RefreshTokenAuthenticator implements Authenticator {
        private final TokenStore tokenStore;
        private final HazriApiService refreshApi;
        private final SessionExpiredListener expiredListener;
        private final Object lock = new Object();

        RefreshTokenAuthenticator(
                TokenStore tokenStore,
                HazriApiService refreshApi,
                SessionExpiredListener expiredListener
        ) {
            this.tokenStore = tokenStore;
            this.refreshApi = refreshApi;
            this.expiredListener = expiredListener;
        }

        @Override
        public Request authenticate(Route route, Response response) throws IOException {
            if (responseCount(response) >= 2) {
                return null;
            }
            String path = response.request().url().encodedPath();
            if (path.endsWith("/auth/login") || path.endsWith("/auth/activate") || path.endsWith("/auth/refresh")) {
                return null;
            }

            synchronized (lock) {
                String currentAccess = tokenStore.getAccessToken();
                String usedHeader = response.request().header("Authorization");
                String usedToken = usedHeader != null && usedHeader.startsWith("Bearer ")
                        ? usedHeader.substring(7)
                        : null;

                // Another concurrent request already rotated the token; retry with the fresh access token.
                if (currentAccess != null && !currentAccess.isEmpty() && !currentAccess.equals(usedToken)) {
                    return response.request().newBuilder()
                            .header("Authorization", "Bearer " + currentAccess)
                            .build();
                }

                String refreshToken = tokenStore.getRefreshToken();
                if (refreshToken == null || refreshToken.isEmpty()) {
                    handleExpired();
                    return null;
                }

                retrofit2.Response<AuthDtos.AuthResponse> refreshResp = refreshApi.refresh(
                        new AuthDtos.RefreshRequest(refreshToken, tokenStore.getDeviceKeyId())
                ).execute();
                if (refreshResp.isSuccessful() && refreshResp.body() != null) {
                    tokenStore.saveAuth(refreshResp.body());
                    return response.request().newBuilder()
                            .header("Authorization", "Bearer " + refreshResp.body().accessToken)
                            .build();
                }
                handleExpired();
                return null;
            }
        }

        private void handleExpired() {
            tokenStore.clearAuth();
            if (expiredListener != null) {
                expiredListener.onSessionExpired();
            }
        }

        private static int responseCount(Response response) {
            int count = 1;
            Response prior = response.priorResponse();
            while (prior != null) {
                count++;
                prior = prior.priorResponse();
            }
            return count;
        }
    }
}
