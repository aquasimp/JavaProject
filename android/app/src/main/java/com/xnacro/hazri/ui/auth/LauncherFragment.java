package com.xnacro.hazri.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.MainActivity;
import com.xnacro.hazri.R;
import com.xnacro.hazri.data.remote.dto.DeviceDtos;
import com.xnacro.hazri.databinding.FragmentLauncherBinding;
import com.xnacro.hazri.security.TokenStore;

/**
 * Cold-start router directing authenticated users to Student Home, Device Binding, or Teacher Home.
 */
public class LauncherFragment extends Fragment {

    private FragmentLauncherBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLauncherBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        routeInitialDestination();
    }

    private void routeInitialDestination() {
        AppContainer c = ((HazriApp) requireActivity().getApplication()).container();
        NavController nav = NavHostFragment.findNavController(this);

        if (!c.tokenStore.isLoggedIn()) {
            nav.navigate(R.id.action_launcher_to_welcome);
            return;
        }

        TokenStore.SessionState session = c.tokenStore.getSession();
        if (session == null || session.role == null) {
            nav.navigate(R.id.action_launcher_to_welcome);
            return;
        }

        if ("TEACHER".equalsIgnoreCase(session.role) || "ADMIN".equalsIgnoreCase(session.role)) {
            nav.navigate(R.id.action_launcher_to_teacher_home);
            return;
        }

        c.deviceRepository.fetchMyDevice(result -> {
            if (!isAdded()) {
                return;
            }
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).refreshDemoBanner();
            }
            if (result.success && result.data != null) {
                DeviceDtos.DeviceBindingResponse dev = result.data;
                String localKeyId = c.keystoreManager.getLocalKeyId();
                boolean keyMatches = localKeyId != null && localKeyId.equals(dev.keyId);
                if ("ACTIVE".equalsIgnoreCase(dev.status) && keyMatches) {
                    nav.navigate(R.id.action_launcher_to_student_home);
                } else {
                    nav.navigate(R.id.action_launcher_to_device_setup);
                }
                return;
            }

            if ("NETWORK_ERROR".equals(result.errorCode)) {
                String localKeyId = c.keystoreManager.getLocalKeyId();
                if (localKeyId != null && localKeyId.equals(session.deviceKeyId)) {
                    nav.navigate(R.id.action_launcher_to_student_home);
                    return;
                }
            }
            nav.navigate(R.id.action_launcher_to_device_setup);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
