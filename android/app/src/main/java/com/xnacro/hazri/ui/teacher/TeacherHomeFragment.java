package com.xnacro.hazri.ui.teacher;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.databinding.FragmentTeacherHomeBinding;
import com.xnacro.hazri.databinding.ItemTeacherCourseBinding;

/**
 * Teacher console home displaying open live sessions, today's classes, courses,
 * pending device approval badge, and quick room/course creation (§10.3).
 */
public class TeacherHomeFragment extends Fragment {

    private FragmentTeacherHomeBinding binding;
    private TeacherHomeViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentTeacherHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        AppContainer container = ((HazriApp) requireActivity().getApplication()).container();
        viewModel = new ViewModelProvider(this).get(TeacherHomeViewModel.class);

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menu.add(0, R.id.btnRoleLogout, 0, R.string.btn_logout);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                if (menuItem.getItemId() == R.id.btnRoleLogout) {
                    container.authRepository.logout(() -> {
                        if (isAdded()) {
                            NavHostFragment.findNavController(TeacherHomeFragment.this)
                                    .navigate(R.id.action_global_to_welcome);
                        }
                    });
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        binding.teacherHomeRefresh.setOnRefreshListener(() -> viewModel.loadHome());
        viewModel.getRefreshing().observe(getViewLifecycleOwner(), r ->
                binding.teacherHomeRefresh.setRefreshing(Boolean.TRUE.equals(r)));

        binding.btnNewCourse.setOnClickListener(v -> showNewCourseDialog());
        binding.btnDeviceApprovals.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_teacher_home_to_device_approvals));
        binding.btnCalibrateRooms.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_teacher_home_to_room_calibration));
        binding.btnTeacherLanguage.setOnClickListener(v -> {
            String next = "hi".equals(container.tokenStore.getLanguage()) ? "en" : "hi";
            container.tokenStore.setLanguage(next);
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next));
        });

        viewModel.getUiState().observe(getViewLifecycleOwner(), this::renderState);
        viewModel.loadHome();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.loadHome();
        }
    }

    private void renderState(TeacherHomeViewModel.UiState state) {
        if (binding == null || state == null) {
            return;
        }
        binding.txtTeacherGreeting.setText("Welcome, " + state.greetingName);
        if (state.errorMessage != null && !state.errorMessage.isEmpty()) {
            binding.txtTeacherError.setText(state.errorMessage);
            binding.txtTeacherError.setVisibility(View.VISIBLE);
        } else {
            binding.txtTeacherError.setVisibility(View.GONE);
        }

        String devBtnLabel = getString(R.string.btn_device_approvals)
                + (state.pendingDeviceCount > 0 ? " (" + state.pendingDeviceCount + ")" : "");
        binding.btnDeviceApprovals.setText(devBtnLabel);

        renderOpenSessions(state);
        renderTimetable(state);
        renderCourses(state);
    }

    private void renderOpenSessions(TeacherHomeViewModel.UiState state) {
        binding.openSessionsContainer.removeAllViews();
        if (state.openSessions == null || state.openSessions.isEmpty()) {
            binding.openSessionsSection.setVisibility(View.GONE);
            return;
        }
        binding.openSessionsSection.setVisibility(View.VISIBLE);
        NavController nav = NavHostFragment.findNavController(this);
        for (TeacherHomeViewModel.OpenCourseSession item : state.openSessions) {
            MaterialButton btn = new MaterialButton(requireContext());
            String label = item.course.code + " — " + item.course.name;
            btn.setText("Resume Live Session: " + item.course.code + " (" + item.session.otpMode + ")");
            btn.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("sessionId", item.session.id);
                args.putString("courseLabel", label);
                args.putBoolean("startInPresentMode", false);
                nav.navigate(R.id.action_teacher_home_to_live_monitor, args);
            });
            binding.openSessionsContainer.addView(btn);
        }
    }

    private void renderTimetable(TeacherHomeViewModel.UiState state) {
        binding.teacherTimetableContainer.removeAllViews();
        if (state.todaySlots == null || state.todaySlots.isEmpty()) {
            binding.txtNoTeacherTimetable.setVisibility(View.VISIBLE);
            return;
        }
        binding.txtNoTeacherTimetable.setVisibility(View.GONE);
        NavController nav = NavHostFragment.findNavController(this);
        for (CourseRoomDtos.TimetableSlotResponse slot : state.todaySlots) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(16, 12, 16, 12);

            TextView tv = new TextView(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tv.setLayoutParams(lp);
            tv.setText(slot.startTime + "–" + slot.endTime + "  " + slot.courseCode
                    + (slot.roomName != null ? " (" + slot.roomName + ")" : ""));

            MaterialButton startBtn = new MaterialButton(requireContext());
            startBtn.setText(R.string.btn_start_session);
            startBtn.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("courseId", slot.courseId);
                args.putString("courseLabel", slot.courseCode + " — " + slot.courseName);
                args.putString("defaultRoomId", slot.roomId != null ? slot.roomId : "");
                nav.navigate(R.id.action_teacher_home_to_start_session, args);
            });

            row.addView(tv);
            row.addView(startBtn);
            binding.teacherTimetableContainer.addView(row);
        }
    }

    private void renderCourses(TeacherHomeViewModel.UiState state) {
        binding.teacherCoursesContainer.removeAllViews();
        if (state.courses == null || state.courses.isEmpty()) {
            binding.txtNoTeacherCourses.setVisibility(View.VISIBLE);
            return;
        }
        binding.txtNoTeacherCourses.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        NavController nav = NavHostFragment.findNavController(this);

        for (CourseRoomDtos.CourseResponse c : state.courses) {
            ItemTeacherCourseBinding card = ItemTeacherCourseBinding.inflate(
                    inflater, binding.teacherCoursesContainer, false);
            String title = c.code + " — " + c.name;
            card.txtTeacherCourseTitle.setText(title);
            String meta = (c.term != null ? c.term : "")
                    + (c.batchLabel != null && !c.batchLabel.isEmpty() ? " • " + c.batchLabel : "");
            card.txtTeacherCourseMeta.setText(meta);

            card.btnCourseStartSession.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("courseId", c.id);
                args.putString("courseLabel", title);
                args.putString("defaultRoomId", "");
                nav.navigate(R.id.action_teacher_home_to_start_session, args);
            });
            card.btnCourseRoster.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("courseId", c.id);
                args.putString("courseCode", c.code);
                args.putString("courseName", c.name);
                nav.navigate(R.id.action_teacher_home_to_course_detail, args);
            });
            binding.teacherCoursesContainer.addView(card.getRoot());
        }
    }

    private void showNewCourseDialog() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 0);

        EditText codeInput = new EditText(requireContext());
        codeInput.setHint("Course Code (e.g. CS201)");
        EditText nameInput = new EditText(requireContext());
        nameInput.setHint("Course Name (e.g. Data Structures)");
        EditText termInput = new EditText(requireContext());
        termInput.setHint("Term (e.g. Autumn 2026)");
        EditText batchInput = new EditText(requireContext());
        batchInput.setHint("Batch Label (e.g. B.Tech CSE Sem 3)");

        box.addView(codeInput);
        box.addView(nameInput);
        box.addView(termInput);
        box.addView(batchInput);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.btn_new_course)
                .setView(box)
                .setPositiveButton(R.string.ok, (d, which) -> {
                    String code = codeInput.getText().toString().trim();
                    String name = nameInput.getText().toString().trim();
                    String term = termInput.getText().toString().trim();
                    String batch = batchInput.getText().toString().trim();
                    if (code.isEmpty() || name.isEmpty() || term.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.err_empty_fields, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    viewModel.createCourse(code, name, term, batch, res -> {
                        if (isAdded()) {
                            Toast.makeText(requireContext(),
                                    res.success ? "Course created" : res.errorMessage,
                                    Toast.LENGTH_SHORT).show();
                        }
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
