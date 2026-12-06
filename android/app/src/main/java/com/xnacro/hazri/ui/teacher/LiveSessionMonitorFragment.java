package com.xnacro.hazri.ui.teacher;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.databinding.FragmentLiveMonitorBinding;
import com.xnacro.hazri.databinding.ItemLiveStudentRowBinding;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Teacher Live Session Monitor & Present Mode screen with ETag 3-second polling,
 * {@code FLAG_SECURE} + {@code FLAG_KEEP_SCREEN_ON} in Present Mode, rotating BLE broadcast,
 * pending-review actions, and reasoned manual overrides (§10.3, §10.5).
 */
public class LiveSessionMonitorFragment extends Fragment {

    private FragmentLiveMonitorBinding binding;
    private LiveSessionViewModel viewModel;
    private String sessionId;
    private String courseLabel;
    private boolean inPresentMode;

    private final Handler pollHandler = new Handler(Looper.getMainLooper());
    private final Handler countdownHandler = new Handler(Looper.getMainLooper());

    private AttendanceSessionDtos.LiveMonitorResponse latestMonitor;
    private AttendanceSessionDtos.LiveSecretsResponse latestSecrets;
    private long serverClockOffsetMs;

    private static final String[] FILTER_OPTIONS = {
            "All Students",
            "Pending Review Only",
            "Present / Late",
            "Not Marked / Absent"
    };

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) {
                return;
            }
            viewModel.pollMonitor(sessionId, false);
            if (inPresentMode) {
                viewModel.fetchSecrets(sessionId, true);
            }
            pollHandler.postDelayed(this, 3_000L);
        }
    };

    private final Runnable countdownTask = new Runnable() {
        @Override
        public void run() {
            if (!isAdded() || binding == null) {
                return;
            }
            updateCountdownUi();
            countdownHandler.postDelayed(this, 500L);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLiveMonitorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(LiveSessionViewModel.class);

        Bundle args = getArguments();
        sessionId = args != null ? args.getString("sessionId", "") : "";
        courseLabel = args != null ? args.getString("courseLabel", "") : "";
        inPresentMode = args != null && args.getBoolean("startInPresentMode", false);

        binding.txtMonitorCourseHeader.setText(courseLabel);
        binding.txtPresentCourse.setText(courseLabel);

        binding.spinnerMonitorFilter.setAdapter(new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_dropdown_item, FILTER_OPTIONS));
        binding.spinnerMonitorFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                renderRoster();
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {
            }
        });

        binding.inputSearchMonitor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderRoster();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.liveMonitorRefresh.setOnRefreshListener(() -> viewModel.pollMonitor(sessionId, true));
        viewModel.getRefreshing().observe(getViewLifecycleOwner(), r ->
                binding.liveMonitorRefresh.setRefreshing(Boolean.TRUE.equals(r)));

        binding.btnEnterPresentMode.setOnClickListener(v -> setPresentMode(true));
        binding.btnExitPresent.setOnClickListener(v -> setPresentMode(false));

        binding.btnRegenerateStaticOtp.setOnClickListener(v ->
                viewModel.regenerateStaticOtp(sessionId, res ->
                        Toast.makeText(requireContext(),
                                res.success ? "Static code rotated" : res.errorMessage,
                                Toast.LENGTH_SHORT).show()));

        binding.btnExtend5Min.setOnClickListener(v ->
                viewModel.extendSession(sessionId, 5, res ->
                        Toast.makeText(requireContext(),
                                res.success ? "Extended by 5 minutes" : res.errorMessage,
                                Toast.LENGTH_SHORT).show()));

        binding.btnCloseSession.setOnClickListener(v -> confirmAction(
                "Close Session?",
                "Students who have not marked will be finalized as ABSENT.",
                () -> viewModel.closeSession(sessionId, res ->
                        Toast.makeText(requireContext(),
                                res.success ? "Session closed" : res.errorMessage,
                                Toast.LENGTH_SHORT).show())
        ));

        binding.btnCancelSession.setOnClickListener(v -> confirmAction(
                "Cancel Session?",
                "Cancelled sessions are excluded from attendance totals.",
                () -> viewModel.cancelSession(sessionId, res ->
                        Toast.makeText(requireContext(),
                                res.success ? "Session cancelled" : res.errorMessage,
                                Toast.LENGTH_SHORT).show())
        ));

        viewModel.getMonitor().observe(getViewLifecycleOwner(), data -> {
            latestMonitor = data;
            renderMonitor();
        });

        viewModel.getSecrets().observe(getViewLifecycleOwner(), sec -> {
            latestSecrets = sec;
            if (sec != null && sec.serverTime != null) {
                try {
                    long serverMs = Instant.parse(sec.serverTime).toEpochMilli();
                    serverClockOffsetMs = serverMs - System.currentTimeMillis();
                } catch (Exception ignored) {
                    serverClockOffsetMs = 0L;
                }
            }
            renderPresentSecrets();
        });

        viewModel.getBleStatus().observe(getViewLifecycleOwner(), status -> {
            if (binding != null && status != null) {
                binding.txtPresentBleStatus.setText(status);
            }
        });

        setPresentMode(inPresentMode);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateWindowFlags();
        viewModel.pollMonitor(sessionId, true);
        if (inPresentMode) {
            viewModel.fetchSecrets(sessionId, true);
        }
        pollHandler.removeCallbacks(pollTask);
        pollHandler.postDelayed(pollTask, 3_000L);
        countdownHandler.removeCallbacks(countdownTask);
        countdownHandler.post(countdownTask);
    }

    @Override
    public void onPause() {
        pollHandler.removeCallbacks(pollTask);
        countdownHandler.removeCallbacks(countdownTask);
        viewModel.stopBleAdvertising();
        clearWindowFlags();
        super.onPause();
    }

    private void setPresentMode(boolean enabled) {
        this.inPresentMode = enabled;
        if (binding != null) {
            binding.presentOverlay.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        updateWindowFlags();
        if (enabled) {
            viewModel.fetchSecrets(sessionId, true);
        } else {
            viewModel.stopBleAdvertising();
        }
    }

    private void updateWindowFlags() {
        if (!isAdded()) {
            return;
        }
        if (inPresentMode) {
            requireActivity().getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SECURE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            clearWindowFlags();
        }
    }

    private void clearWindowFlags() {
        if (isAdded()) {
            requireActivity().getWindow().clearFlags(
                    WindowManager.LayoutParams.FLAG_SECURE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void renderMonitor() {
        if (binding == null || latestMonitor == null) {
            return;
        }
        AttendanceSessionDtos.TeacherSessionResponse s = latestMonitor.session;
        if (s != null) {
            binding.txtMonitorStatusMeta.setText(
                    "Status: " + s.status + " • " + s.otpMode + " • Security: " + s.securityLevel);
            boolean isOpen = "OPEN".equalsIgnoreCase(s.status);
            binding.btnCloseSession.setEnabled(isOpen);
            binding.btnExtend5Min.setEnabled(isOpen);
            binding.btnCancelSession.setEnabled(isOpen);
            binding.btnEnterPresentMode.setEnabled(isOpen);
            if (!isOpen && inPresentMode) {
                setPresentMode(false);
            }
        }
        AttendanceSessionDtos.LiveMonitorCounts c = latestMonitor.counts;
        if (c != null) {
            binding.txtMonitorCounters.setText(String.format(
                    Locale.US,
                    "Present: %d  |  Late: %d  |  Pending: %d\nNot Marked: %d  |  Absent/Rej: %d  |  Excused: %d",
                    c.present, c.late, c.pendingReview, c.notMarkedYet, c.absentOrRejected, c.excused
            ));
        }
        renderRoster();
    }

    private void renderPresentSecrets() {
        if (binding == null || latestSecrets == null) {
            return;
        }
        String otp = latestSecrets.currentOtp != null ? latestSecrets.currentOtp : "------";
        binding.txtPresentOtp.setText(otp);
        boolean isStatic = "STATIC".equalsIgnoreCase(latestSecrets.otpMode);
        binding.btnRegenerateStaticOtp.setVisibility(isStatic ? View.VISIBLE : View.GONE);
        updateCountdownUi();
    }

    private void updateCountdownUi() {
        if (binding == null || latestSecrets == null) {
            return;
        }
        if ("STATIC".equalsIgnoreCase(latestSecrets.otpMode)) {
            binding.progressOtpCountdown.setProgress(100);
            binding.txtPresentCountdown.setText("Static session code");
            return;
        }
        try {
            Instant validUntil = Instant.parse(latestSecrets.otpValidUntil);
            Instant nowApprox = Instant.ofEpochMilli(System.currentTimeMillis() + serverClockOffsetMs);
            long remSec = Math.max(0L, Duration.between(nowApprox, validUntil).getSeconds());
            int step = Math.max(1, latestSecrets.otpStepSeconds);
            int pct = (int) Math.min(100L, Math.max(0L, (remSec * 100L) / step));
            binding.progressOtpCountdown.setProgress(pct);
            binding.txtPresentCountdown.setText(remSec + " s remaining");
            if (remSec <= 1L && inPresentMode) {
                viewModel.fetchSecrets(sessionId, true);
            }
        } catch (Exception ignored) {
            binding.txtPresentCountdown.setText("");
        }
    }

    private void renderRoster() {
        if (binding == null || latestMonitor == null || latestMonitor.roster == null) {
            return;
        }
        binding.liveRosterContainer.removeAllViews();
        String query = binding.inputSearchMonitor.getText() == null
                ? "" : binding.inputSearchMonitor.getText().toString().trim().toLowerCase(Locale.ROOT);
        int filterIdx = binding.spinnerMonitorFilter.getSelectedItemPosition();

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (AttendanceSessionDtos.LiveStudentRow row : latestMonitor.roster) {
            if (!matchesFilter(row, query, filterIdx)) {
                continue;
            }
            ItemLiveStudentRowBinding card = ItemLiveStudentRowBinding.inflate(
                    inflater, binding.liveRosterContainer, false);
            card.txtRowStudentName.setText(row.rollNo + " — " + row.fullName);
            card.txtRowStatusPill.setText(row.status);
            applyRowStatusColors(card.txtRowStatusPill, row.status);

            String risk = row.riskScore != null ? "Risk " + row.riskScore + " • " : "";
            String summary = row.evidenceSummary != null ? row.evidenceSummary : "No attempt yet";
            card.txtRowEvidence.setText(risk + summary + (row.otpLocked ? " • [OTP LOCKED]" : ""));

            boolean pending = "PENDING_REVIEW".equalsIgnoreCase(row.status);
            card.btnRowApprove.setVisibility(pending ? View.VISIBLE : View.GONE);
            card.btnRowReject.setVisibility(pending ? View.VISIBLE : View.GONE);

            card.btnRowApprove.setOnClickListener(v -> showReviewDialog(row, true));
            card.btnRowReject.setOnClickListener(v -> showReviewDialog(row, false));
            card.btnRowOverride.setOnClickListener(v -> showOverrideDialog(row));

            binding.liveRosterContainer.addView(card.getRoot());
        }
    }

    private static boolean matchesFilter(AttendanceSessionDtos.LiveStudentRow row, String q, int filterIdx) {
        if (!q.isEmpty()) {
            String roll = row.rollNo == null ? "" : row.rollNo.toLowerCase(Locale.ROOT);
            String name = row.fullName == null ? "" : row.fullName.toLowerCase(Locale.ROOT);
            if (!roll.contains(q) && !name.contains(q)) {
                return false;
            }
        }
        String st = row.status == null ? "" : row.status.toUpperCase(Locale.ROOT);
        switch (filterIdx) {
            case 1:
                return "PENDING_REVIEW".equals(st);
            case 2:
                return "PRESENT".equals(st) || "LATE".equals(st);
            case 3:
                return "NOT_MARKED".equals(st)
                        || "NOT_MARKED_YET".equals(st)
                        || "ABSENT".equals(st)
                        || "REJECTED".equals(st);
            default:
                return true;
        }
    }

    private void applyRowStatusColors(android.widget.TextView tv, String status) {
        int bg = R.color.status_pending_bg;
        int fg = R.color.status_pending_fg;
        if ("PRESENT".equalsIgnoreCase(status) || "EXCUSED".equalsIgnoreCase(status)) {
            bg = R.color.status_present_bg;
            fg = R.color.status_present_fg;
        } else if ("LATE".equalsIgnoreCase(status)) {
            bg = R.color.status_late_bg;
            fg = R.color.status_late_fg;
        } else if ("ABSENT".equalsIgnoreCase(status) || "REJECTED".equalsIgnoreCase(status)) {
            bg = R.color.status_rejected_bg;
            fg = R.color.status_rejected_fg;
        }
        tv.setBackgroundColor(ContextCompat.getColor(requireContext(), bg));
        tv.setTextColor(ContextCompat.getColor(requireContext(), fg));
    }

    private void showReviewDialog(AttendanceSessionDtos.LiveStudentRow row, boolean approve) {
        EditText noteInput = new EditText(requireContext());
        noteInput.setHint("Optional review note");
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle((approve ? "Approve " : "Reject ") + row.rollNo)
                .setMessage(row.evidenceSummary != null ? row.evidenceSummary : "")
                .setView(noteInput)
                .setPositiveButton(R.string.ok, (d, w) -> viewModel.reviewPending(
                        sessionId,
                        row.studentId,
                        approve,
                        approve ? "PRESENT" : "REJECTED",
                        noteInput.getText().toString().trim(),
                        res -> {
                            if (isAdded()) {
                                Toast.makeText(requireContext(),
                                        res.success ? "Updated" : res.errorMessage,
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                ))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showOverrideDialog(AttendanceSessionDtos.LiveStudentRow row) {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 0);

        Spinner statusSpinner = new Spinner(requireContext());
        String[] statuses = {"PRESENT", "LATE", "EXCUSED", "ABSENT"};
        statusSpinner.setAdapter(new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_dropdown_item, statuses));

        EditText reasonInput = new EditText(requireContext());
        reasonInput.setHint("Mandatory audit reason (e.g. Phone battery died)");

        box.addView(statusSpinner);
        box.addView(reasonInput);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Manual Override: " + row.rollNo)
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String reason = reasonInput.getText().toString().trim();
                    if (reason.isEmpty()) {
                        Toast.makeText(requireContext(), "A reason is required for audit logs.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String target = (String) statusSpinner.getSelectedItem();
                    viewModel.overrideStatus(sessionId, row.studentId, target, reason, res -> {
                        if (isAdded()) {
                            Toast.makeText(requireContext(),
                                    res.success ? "Status overridden" : res.errorMessage,
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmAction(String title, String message, Runnable onConfirm) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.ok, (d, w) -> onConfirm.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
