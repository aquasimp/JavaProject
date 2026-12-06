package com.xnacro.hazri.ui.teacher;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.BuildConfig;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.databinding.FragmentTeacherAnalyticsBinding;
import com.xnacro.hazri.databinding.ItemStudentCourseStatBinding;

import java.util.Locale;

/**
 * Teacher Course Analytics & Export screen (trend chart, defaulters, and CSV/XLSX/PDF share via FileProvider).
 */
public class TeacherAnalyticsFragment extends Fragment {

    private FragmentTeacherAnalyticsBinding binding;
    private AppContainer container;
    private String courseId;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentTeacherAnalyticsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        container = ((HazriApp) requireActivity().getApplication()).container();

        Bundle args = getArguments();
        courseId = args != null ? args.getString("courseId", "") : "";
        String courseLabel = args != null ? args.getString("courseLabel", "") : "";
        binding.txtAnalyticsHeader.setText(courseLabel);

        binding.analyticsRefresh.setOnRefreshListener(this::loadSummary);
        binding.btnExportCsv.setOnClickListener(v -> exportReport("csv", "text/csv"));
        binding.btnExportXlsx.setOnClickListener(v -> exportReport(
                "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        binding.btnExportPdf.setOnClickListener(v -> exportReport("pdf", "application/pdf"));

        loadSummary();
    }

    private void loadSummary() {
        binding.analyticsRefresh.setRefreshing(true);
        container.teacherRepository.getCourseSummary(courseId, res -> {
            if (!isAdded() || binding == null) {
                return;
            }
            binding.analyticsRefresh.setRefreshing(false);
            if (!res.success || res.data == null) {
                Toast.makeText(requireContext(), res.errorMessage, Toast.LENGTH_LONG).show();
                return;
            }
            renderSummary(res.data);
        });
    }

    private void renderSummary(AttendanceSessionDtos.CourseSummaryResponse summary) {
        binding.txtAnalyticsMeta.setText(String.format(
                Locale.US,
                "Held Sessions: %d • Threshold: %d%% • Enrolled: %d",
                summary.totalClosedSessions,
                summary.thresholdPercent,
                summary.students != null ? summary.students.size() : 0
        ));

        binding.analyticsTrendContainer.removeAllViews();
        if (summary.trend != null) {
            for (AttendanceSessionDtos.SessionTrendPoint tp : summary.trend) {
                TextView tv = new TextView(requireContext());
                tv.setPadding(16, 10, 16, 10);
                tv.setText(String.format(
                        Locale.US,
                        "%s — Present+Late: %d/%d (%.1f%%)",
                        tp.openedAt,
                        tp.presentCount + tp.lateCount,
                        tp.totalEnrolled,
                        tp.attendancePercentage
                ));
                binding.analyticsTrendContainer.addView(tv);
            }
        }

        binding.analyticsStudentsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        if (summary.students != null) {
            for (AttendanceSessionDtos.CourseStudentStat st : summary.students) {
                ItemStudentCourseStatBinding card = ItemStudentCourseStatBinding.inflate(
                        inflater, binding.analyticsStudentsContainer, false);
                card.txtCourseStandingTitle.setText(st.rollNo + " — " + st.fullName);
                card.txtCoursePercentage.setText(String.format(Locale.US, "%.1f%%", st.percentage));
                card.progressCoursePct.setProgress((int) Math.round(st.percentage));
                card.txtCourseCounts.setText(
                        st.attendedSessions + "/" + st.heldSessions
                                + " (Present: " + st.presentCount
                                + ", Late: " + st.lateCount
                                + ", Absent: " + st.absentCount + ")"
                );
                if (st.defaulter) {
                    card.txtBelowThresholdBadge.setText(R.string.warning_below_75);
                    card.txtBelowThresholdBadge.setVisibility(View.VISIBLE);
                    card.txtCoursePercentage.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_rejected_fg));
                } else {
                    card.txtBelowThresholdBadge.setVisibility(View.GONE);
                    card.txtCoursePercentage.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_present_fg));
                }
                binding.analyticsStudentsContainer.addView(card.getRoot());
            }
        }
    }

    private void exportReport(String format, String mimeType) {
        binding.txtExportStatus.setText("Generating " + format.toUpperCase(Locale.ROOT) + "...");
        binding.txtExportStatus.setVisibility(View.VISIBLE);
        container.teacherRepository.exportCourseReportToCache(requireContext(), courseId, format, res -> {
            if (!isAdded() || binding == null) {
                return;
            }
            if (!res.success || res.data == null) {
                binding.txtExportStatus.setText(res.errorMessage != null ? res.errorMessage : "Export failed");
                return;
            }
            binding.txtExportStatus.setText("Saved " + res.data.getName());
            Uri uri = FileProvider.getUriForFile(
                    requireContext(),
                    BuildConfig.APPLICATION_ID + ".fileprovider",
                    res.data
            );
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType(mimeType);
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Share Hazri Report"));
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
