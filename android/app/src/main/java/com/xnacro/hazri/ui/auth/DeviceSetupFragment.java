package com.xnacro.hazri.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.xnacro.hazri.MainActivity;
import com.xnacro.hazri.R;
import com.xnacro.hazri.databinding.FragmentDeviceSetupBinding;

/**
 * Hardware-backed Keystore attestation binding and approval-status screen (§5.5, §10.2).
 */
public class DeviceSetupFragment extends Fragment {

    private FragmentDeviceSetupBinding binding;
    private DeviceSetupViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentDeviceSetupBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(DeviceSetupViewModel.class);

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menu.add(0, R.id.btnRoleLogout, 0, R.string.btn_logout);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                if (menuItem.getItemId() == R.id.btnRoleLogout) {
                    viewModel.logout(() -> {
                        if (isAdded()) {
                            NavHostFragment.findNavController(DeviceSetupFragment.this)
                                    .navigate(R.id.action_global_to_welcome);
                        }
                    });
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        binding.btnBindDevice.setOnClickListener(v -> viewModel.bindThisDevice());
        binding.btnRefreshStatus.setOnClickListener(v -> viewModel.refreshStatus());
        binding.btnOpenSettings.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_SECURITY_SETTINGS);
            startActivity(intent);
        });
        binding.btnContinueHome.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_device_setup_to_student_home));

        viewModel.getLoading().observe(getViewLifecycleOwner(), isLoading -> {
            boolean busy = Boolean.TRUE.equals(isLoading);
            binding.bindProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnBindDevice.setEnabled(!busy);
            binding.btnRefreshStatus.setEnabled(!busy);
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg == null || msg.isEmpty()) {
                binding.txtBindError.setVisibility(View.GONE);
            } else {
                binding.txtBindError.setText(msg);
                binding.txtBindError.setVisibility(View.VISIBLE);
            }
        });

        viewModel.getUiState().observe(getViewLifecycleOwner(), this::renderState);
        viewModel.refreshStatus();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refreshStatus();
        }
    }

    private void renderState(DeviceSetupViewModel.UiState state) {
        if (binding == null || state == null) {
            return;
        }
        binding.txtScreenLockCheck.setText(formatCheck(
                getString(R.string.check_screen_lock),
                state.readiness.screenLockSecure
        ));
        String bioText = state.readiness.strongBiometricReady
                ? getString(R.string.check_biometric)
                : (state.readiness.credentialFallbackOnly
                ? getString(R.string.check_biometric) + " (PIN/Pattern fallback)"
                : getString(R.string.check_biometric));
        binding.txtBiometricCheck.setText(formatCheck(
                bioText,
                state.readiness.strongBiometricReady || state.readiness.credentialFallbackOnly
        ));
        binding.txtKeystoreCheck.setText(formatCheck(
                getString(R.string.check_keystore),
                state.hasLocalKey && state.localKeyMatchesServer
        ));

        binding.btnOpenSettings.setVisibility(
                !state.readiness.screenLockSecure ? View.VISIBLE : View.GONE
        );

        binding.txtDemoChip.setVisibility(state.demoMode ? View.VISIBLE : View.GONE);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).refreshDemoBanner();
        }

        if (state.serverBinding == null || "NONE".equalsIgnoreCase(state.serverBinding.status)) {
            applyStatusStyle(R.string.status_device_none, R.color.status_pending_bg, R.color.status_pending_fg);
            binding.btnContinueHome.setVisibility(View.GONE);
            binding.btnBindDevice.setVisibility(View.VISIBLE);
            binding.btnBindDevice.setText(R.string.btn_bind_device);
        } else if ("ACTIVE".equalsIgnoreCase(state.serverBinding.status) && state.localKeyMatchesServer) {
            applyStatusStyle(R.string.status_device_active, R.color.status_present_bg, R.color.status_present_fg);
            binding.btnContinueHome.setVisibility(View.VISIBLE);
            binding.btnBindDevice.setVisibility(View.GONE);
        } else if ("PENDING".equalsIgnoreCase(state.serverBinding.status)
                || "PENDING_APPROVAL".equalsIgnoreCase(state.serverBinding.status)) {
            applyStatusStyle(R.string.status_device_pending, R.color.status_late_bg, R.color.status_late_fg);
            binding.btnContinueHome.setVisibility(View.GONE);
            binding.btnBindDevice.setVisibility(View.GONE);
        } else {
            int labelRes = "REVOKED".equalsIgnoreCase(state.serverBinding.status)
                    ? R.string.status_device_revoked
                    : R.string.status_device_none;
            applyStatusStyle(labelRes, R.color.status_rejected_bg, R.color.status_rejected_fg);
            binding.btnContinueHome.setVisibility(View.GONE);
            binding.btnBindDevice.setVisibility(View.VISIBLE);
            binding.btnBindDevice.setText(R.string.btn_rebind_device);
        }
    }

    private String formatCheck(String label, boolean passed) {
        return (passed ? "[OK] " : "[Needed] ") + label;
    }

    private void applyStatusStyle(int textRes, int bgColorRes, int fgColorRes) {
        binding.txtDeviceStatus.setText(textRes);
        binding.txtDeviceStatus.setBackgroundColor(ContextCompat.getColor(requireContext(), bgColorRes));
        binding.txtDeviceStatus.setTextColor(ContextCompat.getColor(requireContext(), fgColorRes));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
