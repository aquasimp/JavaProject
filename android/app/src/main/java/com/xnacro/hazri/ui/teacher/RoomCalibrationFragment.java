package com.xnacro.hazri.ui.teacher;

import android.Manifest;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.databinding.FragmentRoomCalibrationBinding;
import com.xnacro.hazri.databinding.ItemRoomCardBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Classroom management and multi-sample GPS + Wi-Fi BSSID baseline calibration screen (§5.2, §10.3).
 */
public class RoomCalibrationFragment extends Fragment {

    private FragmentRoomCalibrationBinding binding;
    private AppContainer container;
    private String pendingRoomIdToCalibrate;

    private final ActivityResultLauncher<String[]> permLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            results -> {
                if (pendingRoomIdToCalibrate != null) {
                    calibrateRoomNow(pendingRoomIdToCalibrate);
                }
            }
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentRoomCalibrationBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        container = ((HazriApp) requireActivity().getApplication()).container();

        binding.roomsRefresh.setOnRefreshListener(this::loadRooms);
        binding.btnAddRoom.setOnClickListener(v -> showNewRoomDialog());
        loadRooms();
    }

    private void loadRooms() {
        binding.roomsRefresh.setRefreshing(true);
        container.teacherRepository.listRooms(res -> {
            if (!isAdded() || binding == null) {
                return;
            }
            binding.roomsRefresh.setRefreshing(false);
            if (!res.success || res.data == null) {
                Toast.makeText(requireContext(), res.errorMessage, Toast.LENGTH_LONG).show();
                return;
            }
            renderRooms(res.data);
        });
    }

    private void renderRooms(List<CourseRoomDtos.RoomResponse> rooms) {
        binding.roomsListContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (CourseRoomDtos.RoomResponse r : rooms) {
            ItemRoomCardBinding card = ItemRoomCardBinding.inflate(inflater, binding.roomsListContainer, false);
            card.txtRoomTitle.setText(r.name + (r.building != null && !r.building.isEmpty() ? " • " + r.building : ""));
            String cal = r.calibratedAt != null ? "Calibrated (" + r.wifiBaselineApCount + " Wi-Fi APs)" : "Uncalibrated";
            card.txtRoomMeta.setText(String.format(
                    Locale.US,
                    "%s • Radius %.0f m • Center %.4f, %.4f",
                    cal, r.radiusM, r.centerLat, r.centerLng
            ));
            card.btnCalibrateRoom.setOnClickListener(v -> startCalibrate(r.id));
            binding.roomsListContainer.addView(card.getRoot());
        }
    }

    private void startCalibrate(String roomId) {
        if (!container.locationCollector.hasLocationPermission()) {
            pendingRoomIdToCalibrate = roomId;
            permLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        calibrateRoomNow(roomId);
    }

    private void calibrateRoomNow(String roomId) {
        pendingRoomIdToCalibrate = null;
        binding.txtRoomStatusMessage.setText("Collecting GPS fixes & surrounding Wi-Fi BSSIDs...");
        binding.txtRoomStatusMessage.setVisibility(View.VISIBLE);
        binding.roomsRefresh.setRefreshing(true);

        List<CourseRoomDtos.RawWifiScan> wifi = container.wifiScanner.scanForCalibration();
        container.locationCollector.collectSamples((samples, err) -> {
            if (!isAdded() || binding == null) {
                return;
            }
            if (samples == null || samples.isEmpty()) {
                binding.roomsRefresh.setRefreshing(false);
                binding.txtRoomStatusMessage.setText(err != null ? err : "Failed to collect GPS samples");
                return;
            }
            List<CourseRoomDtos.CalibrationSample> calSamples = new ArrayList<>();
            for (AttendanceSessionDtos.LocationSampleDto s : samples) {
                calSamples.add(new CourseRoomDtos.CalibrationSample(s.lat, s.lng, s.accuracyM));
            }
            container.teacherRepository.calibrateRoom(
                    roomId,
                    new CourseRoomDtos.CalibrateRoomRequest(calSamples, wifi, null),
                    res -> {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.roomsRefresh.setRefreshing(false);
                        binding.txtRoomStatusMessage.setText(
                                res.success ? "Room calibrated (" + samples.size() + " GPS, " + wifi.size() + " APs)"
                                        : (res.errorMessage != null ? res.errorMessage : "Calibration failed")
                        );
                        loadRooms();
                    }
            );
        });
    }

    private void showNewRoomDialog() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 0);

        EditText nameInput = new EditText(requireContext());
        nameInput.setHint("Room Name (e.g. LH-305)");
        EditText buildingInput = new EditText(requireContext());
        buildingInput.setHint("Building (e.g. Academic Block B)");
        EditText radiusInput = new EditText(requireContext());
        radiusInput.setHint("Radius meters (default 50)");
        radiusInput.setText("50");

        box.addView(nameInput);
        box.addView(buildingInput);
        box.addView(radiusInput);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.btn_new_room)
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String name = nameInput.getText().toString().trim();
                    String building = buildingInput.getText().toString().trim();
                    double radius = 50.0;
                    try {
                        radius = Double.parseDouble(radiusInput.getText().toString().trim());
                    } catch (Exception ignored) {
                    }
                    if (name.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.err_empty_fields, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    double finalRadius = radius;
                    container.locationCollector.collectSamples((samples, err) -> {
                        double lat = (samples != null && !samples.isEmpty()) ? samples.get(0).lat : 24.9200;
                        double lng = (samples != null && !samples.isEmpty()) ? samples.get(0).lng : 86.2200;
                        container.teacherRepository.createRoom(
                                new CourseRoomDtos.CreateRoomRequest(name, building, lat, lng, finalRadius),
                                res -> {
                                    if (isAdded()) {
                                        Toast.makeText(requireContext(),
                                                res.success ? "Room created" : res.errorMessage,
                                                Toast.LENGTH_SHORT).show();
                                        loadRooms();
                                    }
                                }
                        );
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
