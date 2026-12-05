package com.xnacro.hazri.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.tabs.TabLayout;
import com.xnacro.hazri.BuildConfig;
import com.xnacro.hazri.MainActivity;
import com.xnacro.hazri.R;
import com.xnacro.hazri.databinding.FragmentWelcomeAuthBinding;

/**
 * Welcome, Sign-In, and Student Account Activation screen (§5.4, §10.2).
 */
public class WelcomeAuthFragment extends Fragment {

    private FragmentWelcomeAuthBinding binding;
    private AuthViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentWelcomeAuthBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        if (BuildConfig.DEBUG) {
            binding.debugUrlLayout.setVisibility(View.VISIBLE);
            binding.inputDebugUrl.setText(viewModel.currentApiBaseUrl());
        } else {
            binding.debugUrlLayout.setVisibility(View.GONE);
        }

        binding.authTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean activateMode = tab.getPosition() == 1;
                binding.loginPanel.setVisibility(activateMode ? View.GONE : View.VISIBLE);
                binding.activatePanel.setVisibility(activateMode ? View.VISIBLE : View.GONE);
                binding.authError.setVisibility(View.GONE);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        binding.btnLogin.setOnClickListener(v -> viewModel.login(
                textOf(binding.inputLoginIdentifier),
                textOf(binding.inputLoginPassword),
                BuildConfig.DEBUG ? textOf(binding.inputDebugUrl) : null
        ));

        binding.btnActivate.setOnClickListener(v -> viewModel.activate(
                textOf(binding.inputRollNo),
                textOf(binding.inputActivationCode),
                textOf(binding.inputNewPassword),
                BuildConfig.DEBUG ? textOf(binding.inputDebugUrl) : null
        ));

        viewModel.getLoading().observe(getViewLifecycleOwner(), isLoading -> {
            boolean busy = Boolean.TRUE.equals(isLoading);
            binding.authProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnLogin.setEnabled(!busy);
            binding.btnActivate.setEnabled(!busy);
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg == null || msg.isEmpty()) {
                binding.authError.setVisibility(View.GONE);
            } else {
                binding.authError.setText(msg);
                binding.authError.setVisibility(View.VISIBLE);
            }
        });

        viewModel.getNextDestination().observe(getViewLifecycleOwner(), dest -> {
            if (dest == null) {
                return;
            }
            viewModel.consumeDestination();
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).refreshDemoBanner();
            }
            NavController nav = NavHostFragment.findNavController(this);
            switch (dest) {
                case TEACHER_HOME:
                    nav.navigate(R.id.action_welcome_to_teacher_home);
                    break;
                case STUDENT_HOME:
                    nav.navigate(R.id.action_welcome_to_student_home);
                    break;
                case DEVICE_SETUP:
                default:
                    nav.navigate(R.id.action_welcome_to_device_setup);
                    break;
            }
        });
    }

    private String textOf(com.google.android.material.textfield.TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
