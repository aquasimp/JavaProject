package com.xnacro.hazri.ui.student;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.databinding.FragmentStudentAttendanceBinding;
import com.xnacro.hazri.databinding.ItemStudentCourseStatBinding;
import com.xnacro.hazri.databinding.ItemStudentHistoryBinding;
import com.xnacro.hazri.domain.BunkMath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Student Attendance & interactive Bunk / Catch-Up Calculator screen (§10.2).
 */
public class StudentAttendanceFragment extends Fragment {

    private FragmentStudentAttendanceBinding binding;
    private StudentAttendanceViewModel viewModel;
    private List<AttendanceSessionDtos.StudentCourseSummary> currentCourses = Collections.emptyList();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentAttendanceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(StudentAttendanceViewModel.class);

        binding.attendanceRefresh.setOnRefreshListener(() -> viewModel.loadReport());
        viewModel.getLoading().observe(getViewLifecycleOwner(), loading ->
                binding.attendanceRefresh.setRefreshing(Boolean.TRUE.equals(loading)));

        binding.btnBunkCompute.setOnClickListener(v -> recomputeBunkMath());
        binding.spinnerBunkCourse.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                if (position >= 0 && position < currentCourses.size()) {
                    AttendanceSessionDtos.StudentCourseSummary c = currentCourses.get(position);
                    binding.inputBunkHeld.setText(String.valueOf(c.heldSessions));
                    binding.inputBunkAttended.setText(String.valueOf(c.attendedSessions));
                    binding.inputBunkTarget.setText(String.valueOf(c.thresholdPercent > 0 ? c.thresholdPercent : 75));
                    recomputeBunkMath();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        viewModel.getReport().observe(getViewLifecycleOwner(), this::renderReport);
        viewModel.loadReport();
    }

    private void renderReport(AttendanceSessionDtos.StudentReportResponse report) {
        if (binding == null || report == null) {
            return;
        }
        currentCourses = report.courses != null ? report.courses : Collections.emptyList();

        boolean anyPending = false;
        binding.attendanceCoursesContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        List<String> spinnerLabels = new ArrayList<>();

        for (AttendanceSessionDtos.StudentCourseSummary c : currentCourses) {
            if (c.pendingReviewCount > 0) {
                anyPending = true;
            }
            spinnerLabels.add(c.courseCode + " (" + c.attendedSessions + "/" + c.heldSessions + ")");

            ItemStudentCourseStatBinding card = ItemStudentCourseStatBinding.inflate(
                    inflater, binding.attendanceCoursesContainer, false);
            card.txtCourseStandingTitle.setText(c.courseCode + " — " + c.courseName);
            card.txtCoursePercentage.setText(String.format(Locale.US, "%.1f%%", c.percentage));
            card.progressCoursePct.setProgress((int) Math.round(c.percentage));
            card.txtCourseCounts.setText(
                    "Attended " + c.attendedSessions + " / " + c.heldSessions
                            + " | Excused: " + c.excusedCount
                            + " | Pending: " + c.pendingReviewCount
            );
            if (c.belowThreshold) {
                card.txtBelowThresholdBadge.setText(R.string.warning_below_75);
                card.txtBelowThresholdBadge.setVisibility(View.VISIBLE);
                card.txtCoursePercentage.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_rejected_fg));
            } else {
                card.txtBelowThresholdBadge.setVisibility(View.GONE);
                card.txtCoursePercentage.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_present_fg));
            }
            binding.attendanceCoursesContainer.addView(card.getRoot());
        }

        binding.txtPendingNotice.setVisibility(anyPending ? View.VISIBLE : View.GONE);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_dropdown_item, spinnerLabels);
        binding.spinnerBunkCourse.setAdapter(adapter);

        renderHistory(report.history);
    }

    private void renderHistory(List<AttendanceSessionDtos.StudentHistoryItem> history) {
        binding.attendanceHistoryContainer.removeAllViews();
        if (history == null || history.isEmpty()) {
            binding.txtNoHistory.setVisibility(View.VISIBLE);
            return;
        }
        binding.txtNoHistory.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (AttendanceSessionDtos.StudentHistoryItem h : history) {
            ItemStudentHistoryBinding item = ItemStudentHistoryBinding.inflate(
                    inflater, binding.attendanceHistoryContainer, false);
            item.txtHistoryCourse.setText(h.courseCode + " — " + h.courseName);
            item.txtHistoryStatus.setText(h.status);
            applyStatusPill(item.txtHistoryStatus, h.status);
            String note = h.decisionNote != null && !h.decisionNote.isEmpty() ? " • " + h.decisionNote : "";
            item.txtHistoryMeta.setText(h.openedAt + " (" + h.source + ")" + note);
            binding.attendanceHistoryContainer.addView(item.getRoot());
        }
    }

    private void applyStatusPill(android.widget.TextView tv, String status) {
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

    private void recomputeBunkMath() {
        try {
            int held = parseIntOrZero(binding.inputBunkHeld.getText() == null ? "" : binding.inputBunkHeld.getText().toString());
            int attended = parseIntOrZero(binding.inputBunkAttended.getText() == null ? "" : binding.inputBunkAttended.getText().toString());
            int target = parseIntOrZero(binding.inputBunkTarget.getText() == null ? "75" : binding.inputBunkTarget.getText().toString());
            BunkMath.Summary summary = BunkMath.calculate(held, attended, target);
            if (!summary.recoverable) {
                binding.txtBunkResult.setText(getString(R.string.bunk_not_recoverable));
                binding.txtBunkResult.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_rejected_fg));
            } else if (summary.safe) {
                binding.txtBunkResult.setText(getString(R.string.bunk_can_miss, summary.classesCanMiss));
                binding.txtBunkResult.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_present_fg));
            } else {
                binding.txtBunkResult.setText(getString(R.string.bunk_must_attend, summary.classesMustAttend, summary.thresholdPercent));
                binding.txtBunkResult.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_rejected_fg));
            }
        } catch (IllegalArgumentException ex) {
            binding.txtBunkResult.setText(ex.getMessage());
            binding.txtBunkResult.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_rejected_fg));
        }
    }

    private static int parseIntOrZero(String s) {
        String clean = s == null ? "" : s.trim();
        if (clean.isEmpty()) {
            return 0;
        }
        return Integer.parseInt(clean);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
