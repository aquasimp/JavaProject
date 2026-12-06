package com.xnacro.hazri.ui.student;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.databinding.FragmentStudentHomeBinding;
import com.xnacro.hazri.databinding.ItemLiveSessionCardBinding;
import com.xnacro.hazri.databinding.ItemStudentCourseStatBinding;

import java.util.Locale;

/**
 * Student home dashboard displaying live attendance sessions, today's timetable, and course standings (§10.2).
 */
public class StudentHomeFragment extends Fragment {

    private FragmentStudentHomeBinding binding;
    private StudentHomeViewModel viewModel;
    private boolean showWeeklyTimetable = false;
    private StudentHomeViewModel.UiState latestState;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(StudentHomeViewModel.class);

        binding.studentHomeRefresh.setOnRefreshListener(() -> viewModel.loadHome());
        viewModel.getRefreshing().observe(getViewLifecycleOwner(), refreshing ->
                binding.studentHomeRefresh.setRefreshing(Boolean.TRUE.equals(refreshing)));

        binding.btnToggleTimetableScope.setOnClickListener(v -> {
            showWeeklyTimetable = !showWeeklyTimetable;
            if (latestState != null) {
                renderTodayTimetable(latestState);
            }
        });

        viewModel.getUiState().observe(getViewLifecycleOwner(), state -> {
            latestState = state;
            renderState(state);
        });
        viewModel.loadHome();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.loadHome();
        }
    }

    private void renderState(StudentHomeViewModel.UiState state) {
        if (binding == null || state == null) {
            return;
        }
        binding.txtStudentGreeting.setText("Welcome, " + state.greetingName);

        if (state.errorMessage != null && !state.errorMessage.isEmpty()) {
            binding.txtStudentHomeError.setText(state.errorMessage);
            binding.txtStudentHomeError.setVisibility(View.VISIBLE);
        } else {
            binding.txtStudentHomeError.setVisibility(View.GONE);
        }

        renderLiveSessions(state);
        renderTodayTimetable(state);
        renderCourses(state);
    }

    private void renderLiveSessions(StudentHomeViewModel.UiState state) {
        binding.liveSessionsContainer.removeAllViews();
        if (state.liveSessions == null || state.liveSessions.isEmpty()) {
            binding.txtNoLiveSessions.setVisibility(View.VISIBLE);
            return;
        }
        binding.txtNoLiveSessions.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (AttendanceSessionDtos.ActiveStudentSessionResponse session : state.liveSessions) {
            ItemLiveSessionCardBinding card = ItemLiveSessionCardBinding.inflate(
                    inflater, binding.liveSessionsContainer, false);
            card.txtLiveCourseTitle.setText(session.courseCode + " — " + session.courseName);
            String meta = "Mode: " + session.otpMode + " | Security: " + session.securityLevel
                    + (session.bleRequired ? " | BLE Beacon" : "");
            card.txtLiveMeta.setText(meta);
            card.btnMarkNow.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("sessionId", session.id);
                args.putString("courseCode", session.courseCode != null ? session.courseCode : "");
                args.putString("courseName", session.courseName != null ? session.courseName : "");
                args.putString("otpMode", session.otpMode != null ? session.otpMode : "ROTATING");
                args.putBoolean("bleRequired", session.bleRequired);
                args.putString("securityLevel", session.securityLevel != null ? session.securityLevel : "MEDIUM");
                NavHostFragment.findNavController(this).navigate(R.id.action_student_home_to_mark, args);
            });
            binding.liveSessionsContainer.addView(card.getRoot());
        }
    }

    private void renderTodayTimetable(StudentHomeViewModel.UiState state) {
        binding.txtTimetableHeader.setText(showWeeklyTimetable
                ? R.string.weekly_timetable_header
                : R.string.today_timetable_header);
        binding.btnToggleTimetableScope.setText(showWeeklyTimetable
                ? R.string.btn_view_today
                : R.string.btn_view_week);

        binding.todayTimetableContainer.removeAllViews();
        java.util.List<CourseRoomDtos.TimetableSlotResponse> slots = showWeeklyTimetable
                ? state.weeklySlots
                : state.todaySlots;
        if (slots == null || slots.isEmpty()) {
            binding.txtNoTimetable.setVisibility(View.VISIBLE);
            return;
        }
        binding.txtNoTimetable.setVisibility(View.GONE);
        for (CourseRoomDtos.TimetableSlotResponse slot : slots) {
            TextView tv = new TextView(requireContext());
            tv.setPadding(24, 18, 24, 18);
            tv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.hazri_surface_card));
            String dayPrefix = showWeeklyTimetable && slot.dayOfWeek != null
                    ? slot.dayOfWeek.substring(0, Math.min(3, slot.dayOfWeek.length())).toUpperCase(Locale.US) + "  "
                    : "";
            String roomLabel = slot.roomName != null ? " • " + slot.roomName : "";
            tv.setText(dayPrefix + slot.startTime + "–" + slot.endTime + "  " + slot.courseCode + " — " + slot.courseName + roomLabel);
            binding.todayTimetableContainer.addView(tv);
        }
    }

    private void renderCourses(StudentHomeViewModel.UiState state) {
        binding.courseStandingContainer.removeAllViews();
        if (state.courses == null || state.courses.isEmpty()) {
            binding.txtNoCourses.setVisibility(View.VISIBLE);
            return;
        }
        binding.txtNoCourses.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (AttendanceSessionDtos.StudentCourseSummary course : state.courses) {
            ItemStudentCourseStatBinding card = ItemStudentCourseStatBinding.inflate(
                    inflater, binding.courseStandingContainer, false);
            card.txtCourseStandingTitle.setText(course.courseCode + " — " + course.courseName);
            int pctInt = (int) Math.round(course.percentage);
            card.txtCoursePercentage.setText(String.format(Locale.US, "%.1f%%", course.percentage));
            card.progressCoursePct.setProgress(Math.max(0, Math.min(100, pctInt)));
            card.txtCourseCounts.setText(
                    course.attendedSessions + " / " + course.heldSessions + " classes"
                            + " (Present: " + course.presentCount
                            + ", Late: " + course.lateCount
                            + (course.pendingReviewCount > 0 ? ", Pending: " + course.pendingReviewCount : "") + ")"
            );

            int fgColor = course.belowThreshold
                    ? ContextCompat.getColor(requireContext(), R.color.status_rejected_fg)
                    : ContextCompat.getColor(requireContext(), R.color.status_present_fg);
            card.txtCoursePercentage.setTextColor(fgColor);

            if (course.belowThreshold) {
                card.txtBelowThresholdBadge.setText(R.string.warning_below_75);
                card.txtBelowThresholdBadge.setVisibility(View.VISIBLE);
            } else {
                card.txtBelowThresholdBadge.setVisibility(View.GONE);
            }

            card.getRoot().setOnClickListener(v ->
                    NavHostFragment.findNavController(this).navigate(R.id.action_student_home_to_attendance));
            binding.courseStandingContainer.addView(card.getRoot());
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
