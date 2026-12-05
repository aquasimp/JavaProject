package com.xnacro.hazri.ui.student;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.databinding.FragmentMarkAttendanceBinding;
import com.xnacro.hazri.domain.MarkState;

import java.util.ArrayList;
import java.util.List;

/**
 * Mark Attendance screen enforcing {@code FLAG_SECURE}, sensor readiness before OTP entry,
 * animated proof checklist, biometric signing, and localized outcome feedback (§10.2, §10.5).
 */
public class MarkAttendanceFragment extends Fragment {

    private FragmentMarkAttendanceBinding binding;
    private MarkAttendanceViewModel viewModel;
    private String sessionId;

    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            results -> {
                if (viewModel != null) {
                    viewModel.refreshSensorReadiness();
                }
            }
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentMarkAttendanceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(MarkAttendanceViewModel.class);

        Bundle args = getArguments();
        sessionId = args != null ? args.getString("sessionId", "") : "";
        String courseCode = args != null ? args.getString("courseCode", "") : "";
        String courseName = args != null ? args.getString("courseName", "") : "";
        String otpMode = args != null ? args.getString("otpMode", "ROTATING_60S") : "ROTATING_60S";
        String secLevel = args != null ? args.getString("securityLevel", "MEDIUM") : "MEDIUM";
        boolean bleReq = args != null && args.getBoolean("bleRequired", false);

        binding.txtMarkCourseHeader.setText(courseCode + " — " + courseName);
        binding.txtMarkSecurityInfo.setText(
                "Mode: " + otpMode + " | Security: " + secLevel + (bleReq ? " | BLE room check" : ""));

        binding.btnGrantSensors.setOnClickListener(v -> requestSensorPermissions());
        binding.btnOpenLocationSettings.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));

        binding.btnSubmitAttendance.setOnClickListener(v -> {
            String otp = binding.inputOtpCode.getText() == null
                    ? "" : binding.inputOtpCode.getText().toString();
            viewModel.startVerificationAndMark(this, sessionId, otp);
        });

        binding.btnOutcomeAction.setOnClickListener(v -> {
            MarkAttendanceViewModel.StepProgress cur = viewModel.getProgress().getValue();
            if (cur != null && cur.outcome != null
                    && ("PRESENT".equalsIgnoreCase(cur.outcome.outcome)
                    || "LATE".equalsIgnoreCase(cur.outcome.outcome))) {
                NavHostFragment.findNavController(this).popBackStack();
            } else {
                viewModel.refreshSensorReadiness();
            }
        });

        viewModel.getProgress().observe(getViewLifecycleOwner(), this::renderProgress);
        viewModel.refreshSensorReadiness();
    }

    @Override
    public void onResume() {
        super.onResume();
        requireActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (viewModel != null) {
            MarkAttendanceViewModel.StepProgress cur = viewModel.getProgress().getValue();
            if (cur == null || cur.state == MarkState.CHECKING_PERMISSIONS || cur.state == MarkState.IDLE) {
                viewModel.refreshSensorReadiness();
            }
        }
    }

    @Override
    public void onPause() {
        requireActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        super.onPause();
    }

    private void requestSensorPermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN);
        }
        permissionLauncher.launch(perms.toArray(new String[0]));
    }

    private void renderProgress(MarkAttendanceViewModel.StepProgress step) {
        if (binding == null || step == null) {
            return;
        }

        boolean needPerm = !viewModel.hasLocationPermission();
        boolean needLocOn = !viewModel.isLocationEnabled();
        binding.cardPermissionPrompt.setVisibility((needPerm || needLocOn) ? View.VISIBLE : View.GONE);
        binding.btnGrantSensors.setVisibility(needPerm ? View.VISIBLE : View.GONE);
        binding.btnOpenLocationSettings.setVisibility(needLocOn ? View.VISIBLE : View.GONE);

        binding.stepPermCheck.setText((step.permissionsOk ? "[OK] " : "[Pending] ") + getString(R.string.mark_step_permissions));
        binding.stepGpsCheck.setText((step.gpsReady ? "[OK] " : "[...] ") + getString(R.string.mark_step_location));
        binding.stepRoomCheck.setText((step.roomProofDone ? "[OK] " : "[...] ") + getString(R.string.mark_step_room));
        binding.stepBiometricCheck.setText((step.biometricDone ? "[OK] " : "[...] ") + getString(R.string.mark_step_biometric));

        boolean busy = step.state == MarkState.COLLECTING
                || step.state == MarkState.AWAITING_BIOMETRIC
                || step.state == MarkState.SUBMITTING;
        binding.markProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.btnSubmitAttendance.setEnabled(!busy && step.permissionsOk);
        binding.inputOtpCode.setEnabled(!busy && step.permissionsOk);

        if (step.statusHint != null) {
            binding.txtMarkStateHint.setText(step.statusHint);
            binding.txtMarkStateHint.setVisibility(View.VISIBLE);
        } else {
            binding.txtMarkStateHint.setVisibility(View.GONE);
        }

        if (step.state == MarkState.DONE && step.outcome != null) {
            showOutcomeCard(step);
            triggerHapticPulse();
        } else if (step.state == MarkState.ERROR) {
            showErrorCard(step);
        } else {
            binding.cardOutcome.setVisibility(View.GONE);
        }
    }

    private void showOutcomeCard(MarkAttendanceViewModel.StepProgress step) {
        AttendanceSessionDtos.MarkAttendanceResponse out = step.outcome;
        binding.cardOutcome.setVisibility(View.VISIBLE);
        int bgColor;
        int fgColor;
        int titleRes;
        String outcome = out.outcome == null ? "REJECTED" : out.outcome;
        switch (outcome) {
            case "PRESENT":
                titleRes = R.string.outcome_present;
                bgColor = R.color.status_present_bg;
                fgColor = R.color.status_present_fg;
                binding.btnOutcomeAction.setText(R.string.close);
                break;
            case "LATE":
                titleRes = R.string.outcome_late;
                bgColor = R.color.status_late_bg;
                fgColor = R.color.status_late_fg;
                binding.btnOutcomeAction.setText(R.string.close);
                break;
            case "PENDING_REVIEW":
                titleRes = R.string.outcome_pending;
                bgColor = R.color.status_pending_bg;
                fgColor = R.color.status_pending_fg;
                binding.btnOutcomeAction.setText(R.string.close);
                break;
            default:
                titleRes = R.string.outcome_rejected;
                bgColor = R.color.status_rejected_bg;
                fgColor = R.color.status_rejected_fg;
                binding.btnOutcomeAction.setText(out.retryable ? R.string.retry : R.string.close);
                break;
        }
        binding.cardOutcome.setCardBackgroundColor(ContextCompat.getColor(requireContext(), bgColor));
        binding.txtOutcomeTitle.setText(titleRes);
        binding.txtOutcomeTitle.setTextColor(ContextCompat.getColor(requireContext(), fgColor));
        binding.txtOutcomeReason.setText(step.errorReasonMessage != null ? step.errorReasonMessage : "");
        binding.txtOutcomeHint.setText(step.errorHint != null ? step.errorHint : "");
    }

    private void showErrorCard(MarkAttendanceViewModel.StepProgress step) {
        binding.cardOutcome.setVisibility(View.VISIBLE);
        binding.cardOutcome.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.status_rejected_bg));
        binding.txtOutcomeTitle.setText(R.string.outcome_rejected);
        binding.txtOutcomeTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_rejected_fg));
        binding.txtOutcomeReason.setText(step.errorReasonMessage != null ? step.errorReasonMessage : "");
        binding.txtOutcomeHint.setText(step.errorHint != null ? step.errorHint : "");
        binding.btnOutcomeAction.setText(R.string.retry);
    }

    @SuppressWarnings("deprecation")
    private void triggerHapticPulse() {
        try {
            Vibrator vibrator;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) requireContext().getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = vm != null ? vm.getDefaultVibrator() : null;
            } else {
                vibrator = (Vibrator) requireContext().getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {
            // Haptics are optional polish.
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
