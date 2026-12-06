package com.xnacro.hazri.ui.teacher;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.AttendanceSessionDtos;
import com.xnacro.hazri.data.remote.dto.CourseRoomDtos;
import com.xnacro.hazri.databinding.FragmentTeacherCourseDetailBinding;
import com.xnacro.hazri.databinding.ItemRosterEntryBinding;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Teacher Course Detail screen for roster inspection, SAF CSV import, student onboarding,
 * activation code sharing, timetable slot creation, and jumping to sessions/analytics (§10.3).
 */
public class TeacherCourseDetailFragment extends Fragment {

    private FragmentTeacherCourseDetailBinding binding;
    private TeacherCourseDetailViewModel viewModel;
    private String courseId;
    private String courseCode;
    private String courseName;
    private List<CourseRoomDtos.RoomResponse> cachedRooms = new ArrayList<>();

    private final ActivityResultLauncher<String[]> csvPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            this::handleCsvPicked
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentTeacherCourseDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(TeacherCourseDetailViewModel.class);

        Bundle args = getArguments();
        courseId = args != null ? args.getString("courseId", "") : "";
        courseCode = args != null ? args.getString("courseCode", "") : "";
        courseName = args != null ? args.getString("courseName", "") : "";
        String label = courseCode + " — " + courseName;

        binding.txtCourseDetailHeader.setText(label);

        binding.courseDetailRefresh.setOnRefreshListener(() -> viewModel.loadCourse(courseId));
        viewModel.getLoading().observe(getViewLifecycleOwner(), l ->
                binding.courseDetailRefresh.setRefreshing(Boolean.TRUE.equals(l)));

        NavController nav = NavHostFragment.findNavController(this);
        binding.btnDetailStartSession.setOnClickListener(v -> {
            Bundle b = new Bundle();
            b.putString("courseId", courseId);
            b.putString("courseLabel", label);
            b.putString("defaultRoomId", "");
            nav.navigate(R.id.action_course_detail_to_start_session, b);
        });
        binding.btnDetailAnalytics.setOnClickListener(v -> {
            Bundle b = new Bundle();
            b.putString("courseId", courseId);
            b.putString("courseLabel", label);
            nav.navigate(R.id.action_course_detail_to_analytics, b);
        });
        binding.btnDetailAddStudent.setOnClickListener(v -> showAddStudentDialog());
        binding.btnDetailImportCsv.setOnClickListener(v ->
                csvPicker.launch(new String[]{"text/csv", "text/comma-separated-values", "text/*"}));
        binding.btnDetailAddTimetable.setOnClickListener(v -> showAddTimetableDialog());

        viewModel.getUiState().observe(getViewLifecycleOwner(), this::renderState);
        viewModel.loadCourse(courseId);
    }

    private void renderState(TeacherCourseDetailViewModel.UiState state) {
        if (binding == null || state == null) {
            return;
        }
        cachedRooms = state.rooms != null ? state.rooms : new ArrayList<>();
        if (state.errorMessage != null && !state.errorMessage.isEmpty()) {
            binding.txtCourseDetailError.setText(state.errorMessage);
            binding.txtCourseDetailError.setVisibility(View.VISIBLE);
        } else {
            binding.txtCourseDetailError.setVisibility(View.GONE);
        }

        int total = state.roster != null ? state.roster.size() : 0;
        int activated = 0;
        if (state.roster != null) {
            for (CourseRoomDtos.RosterEntryResponse r : state.roster) {
                if (r.activated) {
                    activated++;
                }
            }
        }
        binding.txtCourseDetailSummary.setText(
                "Enrolled: " + total + " • Activated: " + activated + " • Pending: " + (total - activated));

        binding.courseSessionsContainer.removeAllViews();
        NavController nav = NavHostFragment.findNavController(this);
        if (state.sessions != null) {
            for (AttendanceSessionDtos.TeacherSessionResponse s : state.sessions) {
                MaterialButton btn = new MaterialButton(requireContext());
                btn.setText(s.status + " • " + s.otpMode + " • " + s.openedAt);
                btn.setOnClickListener(v -> {
                    Bundle b = new Bundle();
                    b.putString("sessionId", s.id);
                    b.putString("courseLabel", courseCode + " — " + courseName);
                    b.putBoolean("startInPresentMode", false);
                    nav.navigate(R.id.action_course_detail_to_live_monitor, b);
                });
                binding.courseSessionsContainer.addView(btn);
            }
        }

        binding.courseRosterContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        if (state.roster != null) {
            for (CourseRoomDtos.RosterEntryResponse r : state.roster) {
                ItemRosterEntryBinding row = ItemRosterEntryBinding.inflate(
                        inflater, binding.courseRosterContainer, false);
                row.txtRosterName.setText(r.rollNo + " — " + r.fullName);
                row.txtRosterEmail.setText(r.email);
                row.txtRosterBadge.setText(r.activated ? "ACTIVE" : "PENDING");
                int bg = r.activated ? R.color.status_present_bg : R.color.status_late_bg;
                int fg = r.activated ? R.color.status_present_fg : R.color.status_late_fg;
                row.txtRosterBadge.setBackgroundColor(ContextCompat.getColor(requireContext(), bg));
                row.txtRosterBadge.setTextColor(ContextCompat.getColor(requireContext(), fg));
                binding.courseRosterContainer.addView(row.getRoot());
            }
        }
    }

    private void showAddStudentDialog() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 0);

        EditText rollInput = new EditText(requireContext());
        rollInput.setHint("Roll No (e.g. 26CSE030)");
        EditText nameInput = new EditText(requireContext());
        nameInput.setHint("Full Name");
        EditText emailInput = new EditText(requireContext());
        emailInput.setHint("College Email");

        box.addView(rollInput);
        box.addView(nameInput);
        box.addView(emailInput);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.btn_add_student)
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String roll = rollInput.getText().toString().trim();
                    String name = nameInput.getText().toString().trim();
                    String email = emailInput.getText().toString().trim();
                    viewModel.addStudent(courseId, roll, name, email, res -> {
                        if (!isAdded()) {
                            return;
                        }
                        if (res.success && res.data != null) {
                            String msg = res.data.alreadyActive
                                    ? "Enrolled already-active student " + res.data.rollNo
                                    : "Roll: " + res.data.rollNo + "\nActivation Code: " + res.data.activationCode;
                            showActivationShareDialog(msg);
                        } else {
                            Toast.makeText(requireContext(), res.errorMessage, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void handleCsvPicked(@Nullable Uri uri) {
        if (uri == null) {
            return;
        }
        try (InputStream is = requireContext().getContentResolver().openInputStream(uri)) {
            if (is == null) {
                return;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            viewModel.importCsv(courseId, sb.toString(), res -> {
                if (!isAdded()) {
                    return;
                }
                if (res.success && res.data != null) {
                    StringBuilder summary = new StringBuilder("Imported ")
                            .append(res.data.processedCount).append(" students:\n\n");
                    if (res.data.students != null) {
                        for (CourseRoomDtos.AddStudentResponse s : res.data.students) {
                            if (!s.alreadyActive && s.activationCode != null) {
                                summary.append(s.rollNo).append(": ").append(s.activationCode).append('\n');
                            }
                        }
                    }
                    showActivationShareDialog(summary.toString());
                } else {
                    Toast.makeText(requireContext(), res.errorMessage, Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception ex) {
            Toast.makeText(requireContext(), "Failed to read CSV: " + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showActivationShareDialog(String text) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Student Activation Codes")
                .setMessage(text)
                .setPositiveButton(R.string.btn_share_activation_codes, (d, w) -> {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, text);
                    startActivity(Intent.createChooser(send, getString(R.string.btn_share_activation_codes)));
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void showAddTimetableDialog() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 0);

        Spinner daySpinner = new Spinner(requireContext());
        String[] days = {"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"};
        daySpinner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, days));

        EditText startInput = new EditText(requireContext());
        startInput.setHint("Start HH:mm (e.g. 09:00)");
        startInput.setText("09:00");
        EditText endInput = new EditText(requireContext());
        endInput.setHint("End HH:mm (e.g. 10:00)");
        endInput.setText("10:00");

        Spinner roomSpinner = new Spinner(requireContext());
        List<String> roomLabels = new ArrayList<>();
        roomLabels.add("No Fixed Room");
        for (CourseRoomDtos.RoomResponse r : cachedRooms) {
            roomLabels.add(r.name);
        }
        roomSpinner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, roomLabels));

        box.addView(daySpinner);
        box.addView(startInput);
        box.addView(endInput);
        box.addView(roomSpinner);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.btn_add_timetable)
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String day = (String) daySpinner.getSelectedItem();
                    String start = startInput.getText().toString().trim();
                    String end = endInput.getText().toString().trim();
                    int roomIdx = roomSpinner.getSelectedItemPosition();
                    String roomId = roomIdx > 0 ? cachedRooms.get(roomIdx - 1).id : null;
                    viewModel.addTimetableSlot(courseId, day, start, end, roomId, res -> {
                        if (isAdded()) {
                            Toast.makeText(requireContext(),
                                    res.success ? "Timetable slot added" : res.errorMessage,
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
