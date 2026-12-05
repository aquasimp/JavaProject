package com.xnacro.hazri.ui.student;

import android.app.Application;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.BuildConfig;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.repo.ApiResult;
import com.xnacro.hazri.domain.MarkState;
import com.xnacro.hazri.domain.ReasonCodeMapper;
import com.xnacro.hazri.domain.Validators;
import com.xnacro.hazri.security.AttestationHelper;
import com.xnacro.hazri.security.BiometricSigner;
import com.xnacro.hazri.security.TokenStore;
import com.xnacro.hazri.util.SignedEnvelopeBuilder;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * State-machine ViewModel orchestrating challenge request, parallel GPS/Wi-Fi/BLE sensing,
 * single-pass serialization + BiometricPrompt signing, and submission (§5.8, §10.2).
 */
public class MarkAttendanceViewModel extends AndroidViewModel {

    public static final class StepProgress {
        public final MarkState state;
        public final boolean permissionsOk;
        public final boolean gpsReady;
        public final boolean roomProofDone;
        public final boolean biometricDone;
        public final String statusHint;
        public final AttendanceSessionDtos.MarkAttendanceResponse outcome;
        public final String errorReasonMessage;
        public final String errorHint;
        public final boolean retryable;

        public StepProgress(
                MarkState state,
                boolean permissionsOk,
                boolean gpsReady,
                boolean roomProofDone,
                boolean biometricDone,
                String statusHint,
                AttendanceSessionDtos.MarkAttendanceResponse outcome,
                String errorReasonMessage,
                String errorHint,
                boolean retryable
        ) {
            this.state = state;
            this.permissionsOk = permissionsOk;
            this.gpsReady = gpsReady;
            this.roomProofDone = roomProofDone;
            this.biometricDone = biometricDone;
            this.statusHint = statusHint;
            this.outcome = outcome;
            this.errorReasonMessage = errorReasonMessage;
            this.errorHint = errorHint;
            this.retryable = retryable;
        }
    }

    private final AppContainer container;
    private final MutableLiveData<StepProgress> progress = new MutableLiveData<>();

    public MarkAttendanceViewModel(@NonNull Application application) {
        super(application);
        this.container = ((HazriApp) application).container();
        refreshSensorReadiness();
    }

    public LiveData<StepProgress> getProgress() {
        return progress;
    }

    public boolean refreshSensorReadiness() {
        boolean permOk = container.locationCollector.hasLocationPermission()
                && container.locationCollector.isLocationEnabled();
        progress.setValue(new StepProgress(
                permOk ? MarkState.READY : MarkState.CHECKING_PERMISSIONS,
                permOk,
                false,
                false,
                false,
                permOk
                        ? getApplication().getString(R.string.mark_state_ready)
                        : getApplication().getString(R.string.mark_step_permissions),
                null,
                null,
                null,
                true
        ));
        return permOk;
    }

    public boolean hasLocationPermission() {
        return container.locationCollector.hasLocationPermission();
    }

    public boolean isLocationEnabled() {
        return container.locationCollector.isLocationEnabled();
    }

    public void startVerificationAndMark(Fragment fragment, String sessionId, String otpInput) {
        String cleanOtp = otpInput == null ? "" : otpInput.trim();
        if (!Validators.isValidOtp(cleanOtp)) {
            progress.setValue(new StepProgress(
                    MarkState.ERROR,
                    hasLocationPermission() && isLocationEnabled(),
                    false,
                    false,
                    false,
                    null,
                    null,
                    getApplication().getString(R.string.err_invalid_otp),
                    null,
                    true
            ));
            return;
        }

        if (!hasLocationPermission() || !isLocationEnabled()) {
            refreshSensorReadiness();
            return;
        }

        progress.setValue(new StepProgress(
                MarkState.COLLECTING,
                true,
                false,
                false,
                false,
                getApplication().getString(R.string.mark_state_collecting),
                null,
                null,
                null,
                true
        ));

        container.studentRepository.requestChallenge(sessionId, challengeRes -> {
            if (!challengeRes.success || challengeRes.data == null) {
                emitFailure(challengeRes.errorCode, challengeRes.errorMessage, true);
                return;
            }
            collectSensorsAndSign(fragment, sessionId, cleanOtp, challengeRes.data);
        });
    }

    private void collectSensorsAndSign(
            Fragment fragment,
            String sessionId,
            String otp,
            AttendanceSessionDtos.AttendanceChallengeResponse challenge
    ) {
        final List<AttendanceSessionDtos.LocationSampleDto>[] samplesBox = new List[]{null};
        final AttendanceSessionDtos.BlePayload[] bleBox = new AttendanceSessionDtos.BlePayload[]{null};
        final List<AttendanceSessionDtos.WifiScanDto> wifiScans = container.wifiScanner.scanVisibleNetworks();
        final boolean[] gpsDone = {false};
        final boolean[] bleDone = {false};

        AtomicInteger remaining = new AtomicInteger(2);

        Runnable tryProceed = () -> {
            if (remaining.decrementAndGet() != 0) {
                return;
            }
            List<AttendanceSessionDtos.LocationSampleDto> gpsSamples = samplesBox[0];
            if (gpsSamples == null || gpsSamples.isEmpty()) {
                emitFailure("LOCATION_INSUFFICIENT",
                        getApplication().getString(R.string.rc_location_insufficient), true);
                return;
            }

            AttendanceSessionDtos.SignedAttendancePayload payload = buildPayload(
                    sessionId, otp, challenge, gpsSamples, wifiScans, bleBox[0]);
            byte[] exactPayloadBytes = SignedEnvelopeBuilder.serializePayloadBytes(payload);

            progress.setValue(new StepProgress(
                    MarkState.AWAITING_BIOMETRIC,
                    true,
                    true,
                    true,
                    false,
                    getApplication().getString(R.string.mark_state_biometric),
                    null,
                    null,
                    null,
                    true
            ));

            AttestationHelper.DeviceSecurityReadiness readiness = container.attestationHelper.checkReadiness();
            boolean allowFallback = readiness.credentialFallbackOnly;
            container.biometricSigner.authenticateAndSign(
                    fragment,
                    exactPayloadBytes,
                    allowFallback,
                    new BiometricSigner.Callback() {
                        @Override
                        public void onSigned(byte[] derSignature) {
                            submitSignedEnvelope(sessionId, exactPayloadBytes, derSignature);
                        }

                        @Override
                        public void onCancelledOrError(String message) {
                            emitFailure("BIOMETRIC_REQUIRED", message, true);
                        }
                    }
            );
        };

        container.locationCollector.collectSamples((samples, errorMessage) -> {
            samplesBox[0] = samples;
            gpsDone[0] = samples != null && !samples.isEmpty();
            progress.setValue(new StepProgress(
                    MarkState.COLLECTING,
                    true,
                    gpsDone[0],
                    bleDone[0],
                    false,
                    getApplication().getString(R.string.mark_state_collecting),
                    null,
                    null,
                    null,
                    true
            ));
            tryProceed.run();
        });

        container.bleScanner.scanForRoomBeacon(blePayload -> {
            bleBox[0] = blePayload;
            bleDone[0] = true;
            progress.setValue(new StepProgress(
                    MarkState.COLLECTING,
                    true,
                    gpsDone[0],
                    true,
                    false,
                    getApplication().getString(R.string.mark_state_collecting),
                    null,
                    null,
                    null,
                    true
            ));
            tryProceed.run();
        });
    }

    private void submitSignedEnvelope(String sessionId, byte[] exactPayloadBytes, byte[] derSignature) {
        progress.setValue(new StepProgress(
                MarkState.SUBMITTING,
                true,
                true,
                true,
                true,
                getApplication().getString(R.string.mark_state_submitting),
                null,
                null,
                null,
                true
        ));
        AttendanceSessionDtos.SignedEnvelopeRequest envelope =
                SignedEnvelopeBuilder.wrap(exactPayloadBytes, derSignature);

        container.studentRepository.submitAttendance(sessionId, envelope, res -> handleSubmitResponse(res));
    }

    private void handleSubmitResponse(ApiResult<AttendanceSessionDtos.MarkAttendanceResponse> res) {
        if (res.success && res.data != null) {
            AttendanceSessionDtos.MarkAttendanceResponse outcome = res.data;
            String friendlyReason = "";
            if (outcome.reasonCodes != null && !outcome.reasonCodes.isEmpty()) {
                friendlyReason = getApplication().getString(
                        ReasonCodeMapper.stringResFor(outcome.reasonCodes.get(0)));
            }
            progress.setValue(new StepProgress(
                    MarkState.DONE,
                    true,
                    true,
                    true,
                    true,
                    null,
                    outcome,
                    friendlyReason,
                    outcome.hint,
                    outcome.retryable
            ));
        } else {
            emitFailure(res.errorCode, res.errorMessage, true);
        }
    }

    private void emitFailure(String code, String serverDetail, boolean retryable) {
        String friendly = getApplication().getString(ReasonCodeMapper.stringResFor(code));
        progress.setValue(new StepProgress(
                MarkState.ERROR,
                hasLocationPermission() && isLocationEnabled(),
                false,
                false,
                false,
                null,
                null,
                friendly,
                serverDetail,
                retryable
        ));
    }

    private AttendanceSessionDtos.SignedAttendancePayload buildPayload(
            String sessionId,
            String otp,
            AttendanceSessionDtos.AttendanceChallengeResponse challenge,
            List<AttendanceSessionDtos.LocationSampleDto> gpsSamples,
            List<AttendanceSessionDtos.WifiScanDto> wifiScans,
            AttendanceSessionDtos.BlePayload blePayload
    ) {
        TokenStore.SessionState session = container.tokenStore.getSession();
        AttendanceSessionDtos.SignedAttendancePayload p = new AttendanceSessionDtos.SignedAttendancePayload();
        p.v = 1;
        p.sessionId = sessionId;
        p.studentId = session != null ? session.userId : "";
        p.challengeId = challenge.challengeId;
        p.nonce = challenge.nonce;
        p.otp = otp;

        AttendanceSessionDtos.LocationPayload loc = new AttendanceSessionDtos.LocationPayload();
        loc.samples = gpsSamples;
        p.location = loc;

        AttendanceSessionDtos.WifiPayload wifi = new AttendanceSessionDtos.WifiPayload();
        wifi.scans = wifiScans;
        p.wifi = wifi;

        p.ble = blePayload;

        AttendanceSessionDtos.DevicePayload dev = new AttendanceSessionDtos.DevicePayload();
        dev.appVersion = BuildConfig.VERSION_NAME;
        dev.sdkInt = Build.VERSION.SDK_INT;
        dev.flags = container.integrityChecker.collectFlags();
        p.device = dev;

        return p;
    }
}
