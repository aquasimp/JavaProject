package com.xnacro.hazri.ui.teacher;

import android.Manifest;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.databinding.FragmentStartSessionBinding;
import com.xnacro.hazri.domain.SessionSecurityMeter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Start Session wizard with room vs ad-hoc GPS/Wi-Fi anchor capture, OTP mode selection,
 * BLE broadcast option, and live {@link SessionSecurityMeter} feedback (§5.1, §10.3).
 */
public class StartSessionFragment extends Fragment {

    private FragmentStartSessionBinding binding;
    private AppContainer container;
    private String courseId;
    private String courseLabel;
    private String defaultRoomId;

    private List<CourseRoomDtos.RoomResponse> rooms = Collections.emptyList();
    private List<AttendanceSessionDtos.AnchorFix> capturedFixes = Collections.emptyList();
    private List<CourseRoomDtos.RawWifiScan> capturedWifi = Collections.emptyList();

    private static final String[] OTP_LABELS = {
            "Rotating (60s)",
            "Rotating (30s)",
            "Rotating (15s)",
            "Static"
    };
    private static final String[] OTP_MODES = {"ROTATING", "ROTATING", "ROTATING", "STATIC"};
    private static final int[] OTP_STEPS = {60, 30, 15, 60};

    private final ActivityResultLauncher<String[]> sensorPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            results -> captureSensors()
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStartSessionBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        container = ((HazriApp) requireActivity().getApplication()).container();

        Bundle args = getArguments();
        courseId = args != null ? args.getString("courseId", "") : "";
        courseLabel = args != null ? args.getString("courseLabel", "") : "";
        defaultRoomId = args != null ? args.getString("defaultRoomId", "") : "";

        binding.txtStartCourseTitle.setText(courseLabel);

        binding.spinnerOtpMode.setAdapter(new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_dropdown_item, OTP_LABELS));
        binding.spinnerOtpMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                recomputeSecurityMeter();
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });

        binding.switchBleBeacon.setChecked(container.bleAdvertiser.isSupportedAndPermitted());
        binding.switchBleBeacon.setOnCheckedChangeListener((b, checked) -> recomputeSecurityMeter());

        binding.btnCaptureStartSensors.setOnClickListener(v -> ensurePermissionsAndCapture());
        binding.btnOpenSessionSubmit.setOnClickListener(v -> submitOpenSession());

        loadRooms();
    }

    private void loadRooms() {
        container.teacherRepository.listRooms(res -> {
            if (!isAdded() || binding == null) {
                return;
            }
            rooms = res.success && res.data != null ? res.data : Collections.emptyList();
            List<String> labels = new ArrayList<>();
            labels.add("Ad-hoc Current Classroom (GPS + Wi-Fi)");
            int selectedIdx = 0;
            for (int i = 0; i < rooms.size(); i++) {
                CourseRoomDtos.RoomResponse r = rooms.get(i);
                String tag = r.calibratedAt != null ? "Calibrated" : "Needs Calibration";
                labels.add(r.name + " (" + tag + ", " + r.wifiBaselineApCount + " APs)");
                if (r.id != null && r.id.equals(defaultRoomId)) {
                    selectedIdx = i + 1;
                }
            }
            binding.spinnerStartRoom.setAdapter(new ArrayAdapter<>(
                    requireContext(), android.R.layout.simple_spinner_dropdown_item, labels));
            binding.spinnerStartRoom.setSelection(selectedIdx);
            binding.spinnerStartRoom.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    recomputeSecurityMeter();
                }

                @Override
                public void onNothingSelected(AdapterView<?> p) {
                }
            });
            recomputeSecurityMeter();
        });
    }

    private void ensurePermissionsAndCapture() {
        if (!container.locationCollector.hasLocationPermission()) {
            List<String> perms = new ArrayList<>();
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
            perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                perms.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            }
            sensorPermissionLauncher.launch(perms.toArray(new String[0]));
            return;
        }
        captureSensors();
    }

    private void captureSensors() {
        binding.startSessionProgress.setVisibility(View.VISIBLE);
        binding.txtStartSensorStatus.setText("Capturing classroom GPS fixes & Wi-Fi BSSIDs...");
        capturedWifi = container.wifiScanner.scanForCalibration();
        container.locationCollector.collectSamples((samples, err) -> {
            if (!isAdded() || binding == null) {
                return;
            }
            binding.startSessionProgress.setVisibility(View.GONE);
            if (samples != null && !samples.isEmpty()) {
                List<AttendanceSessionDtos.AnchorFix> fixes = new ArrayList<>();
                for (AttendanceSessionDtos.LocationSampleDto s : samples) {
                    fixes.add(new AttendanceSessionDtos.AnchorFix(s.lat, s.lng, s.accuracyM));
                }
                capturedFixes = fixes;
                double medianAcc = samples.get(samples.size() / 2).accuracyM;
                binding.txtStartSensorStatus.setText(
                        "Captured " + fixes.size() + " GPS fixes (acc ~" + Math.round(medianAcc) + " m) and "
                                + capturedWifi.size() + " Wi-Fi APs.");
            } else {
                binding.txtStartSensorStatus.setText(err != null ? err : "Unable to capture GPS fix.");
            }
            recomputeSecurityMeter();
        });
    }

    private void recomputeSecurityMeter() {
        if (binding == null) {
            return;
        }
        int roomIdx = binding.spinnerStartRoom.getSelectedItemPosition();
        CourseRoomDtos.RoomResponse selectedRoom = roomIdx > 0 && roomIdx - 1 < rooms.size()
                ? rooms.get(roomIdx - 1) : null;
        boolean calibrated = selectedRoom != null && selectedRoom.calibratedAt != null;
        int apCount = selectedRoom != null ? selectedRoom.wifiBaselineApCount : capturedWifi.size();
        double anchorAcc = selectedRoom != null ? 15.0
                : (capturedFixes.isEmpty() ? 999.0 : capturedFixes.get(0).accuracyM);
        boolean bleOn = binding.switchBleBeacon.isChecked();
        int otpIdx = Math.max(0, binding.spinnerOtpMode.getSelectedItemPosition());
        String otpMode = OTP_MODES[otpIdx];

        SessionSecurityMeter.Assessment assessment = SessionSecurityMeter.evaluate(
                bleOn, apCount, calibrated, anchorAcc, otpMode);

        int bg;
        int fg;
        int titleRes;
        switch (assessment.level) {
            case HIGH:
                bg = R.color.status_present_bg;
                fg = R.color.status_present_fg;
                titleRes = R.string.security_meter_high;
                break;
            case MEDIUM:
                bg = R.color.status_late_bg;
                fg = R.color.status_late_fg;
                titleRes = R.string.security_meter_medium;
                break;
            default:
                bg = R.color.status_rejected_bg;
                fg = R.color.status_rejected_fg;
                titleRes = R.string.security_meter_low;
                break;
        }
        binding.cardSecurityMeter.setCardBackgroundColor(ContextCompat.getColor(requireContext(), bg));
        binding.txtSecurityMeterSummary.setText(titleRes);
        binding.txtSecurityMeterSummary.setTextColor(ContextCompat.getColor(requireContext(), fg));
        binding.txtSecurityMeterReasons.setText(String.join(" • ", assessment.reasons));
    }

    private void submitOpenSession() {
        binding.txtStartSessionError.setVisibility(View.GONE);
        int roomIdx = binding.spinnerStartRoom.getSelectedItemPosition();
        String roomId = roomIdx > 0 && roomIdx - 1 < rooms.size() ? rooms.get(roomIdx - 1).id : null;
        if (capturedFixes.isEmpty()) {
            binding.txtStartSessionError.setText("Tap 'Capture Classroom Location & Wi-Fi' first so the server verifies you are in the room.");
            binding.txtStartSessionError.setVisibility(View.VISIBLE);
            return;
        }
        int otpIdx = Math.max(0, binding.spinnerOtpMode.getSelectedItemPosition());
        String otpMode = OTP_MODES[otpIdx];
        int stepSeconds = OTP_STEPS[otpIdx];

        int windowMin = parseInt(binding.inputWindowMin.getText() == null ? "10" : binding.inputWindowMin.getText().toString(), 10);
        int lateMin = parseInt(binding.inputLateMin.getText() == null ? "5" : binding.inputLateMin.getText().toString(), 5);
        double radiusM = parseDouble(binding.inputRadiusM.getText() == null ? "50" : binding.inputRadiusM.getText().toString(), 50.0);

        binding.startSessionProgress.setVisibility(View.VISIBLE);
        binding.btnOpenSessionSubmit.setEnabled(false);

        AttendanceSessionDtos.OpenSessionRequest req = new AttendanceSessionDtos.OpenSessionRequest(
                courseId,
                roomId,
                otpMode,
                stepSeconds,
                windowMin,
                lateMin,
                radiusM,
                binding.switchBleBeacon.isChecked(),
                capturedFixes,
                capturedWifi
        );

        container.teacherRepository.openSession(req, res -> {
            if (!isAdded() || binding == null) {
                return;
            }
            binding.startSessionProgress.setVisibility(View.GONE);
            binding.btnOpenSessionSubmit.setEnabled(true);
            if (res.success && res.data != null) {
                Bundle b = new Bundle();
                b.putString("sessionId", res.data.id);
                b.putString("courseLabel", courseLabel);
                b.putBoolean("startInPresentMode", true);
                NavHostFragment.findNavController(this).navigate(
                        R.id.action_start_session_to_live_monitor, b);
            } else {
                binding.txtStartSessionError.setText(res.errorMessage != null ? res.errorMessage : "Unable to open session");
                binding.txtStartSessionError.setVisibility(View.VISIBLE);
            }
        });
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception ex) {
            return def;
        }
    }

    private static double parseDouble(String s, double def) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception ex) {
            return def;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
