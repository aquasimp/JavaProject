package com.xnacro.hazri.ui.teacher;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.databinding.FragmentRolePlaceholderBinding;
import com.xnacro.hazri.security.TokenStore;

/**
 * Teacher console landing screen (expanded with courses, sessions, live monitor, and exports in Phase 7).
 */
public class TeacherHomeFragment extends Fragment {

    private FragmentRolePlaceholderBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentRolePlaceholderBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        AppContainer container = ((HazriApp) requireActivity().getApplication()).container();
        TokenStore.SessionState s = container.tokenStore.getSession();
        String label = s != null
                ? s.fullName + " (" + s.role + ")"
                : getString(R.string.teacher_home_title);
        binding.txtRoleTitle.setText(label);
        binding.btnRoleLogout.setOnClickListener(v -> container.authRepository.logout(() -> {
            if (isAdded()) {
                NavHostFragment.findNavController(this).navigate(R.id.action_global_to_welcome);
            }
        }));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
