package com.xnacro.hazri.ui.student;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.R;
import com.xnacro.hazri.databinding.FragmentStudentProfileBinding;
import com.xnacro.hazri.security.TokenStore;

/**
 * Student profile, bound device status, EN/HI language switcher, and DPDP privacy notice (§10.2).
 */
public class StudentProfileFragment extends Fragment {

    private FragmentStudentProfileBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        AppContainer container = ((HazriApp) requireActivity().getApplication()).container();

        TokenStore.SessionState s = container.tokenStore.getSession();
        if (s != null) {
            binding.txtProfileName.setText(s.fullName != null ? s.fullName : "");
            String roll = s.rollNo != null ? s.rollNo + " • " : "";
            binding.txtProfileMeta.setText(roll + (s.email != null ? s.email : ""));
        }

        binding.chkPrivacyConsent.setChecked(container.tokenStore.isPrivacyAccepted());
        binding.chkPrivacyConsent.setOnCheckedChangeListener((btn, isChecked) ->
                container.tokenStore.setPrivacyAccepted(isChecked));

        container.deviceRepository.fetchMyDevice(res -> {
            if (!isAdded() || binding == null) {
                return;
            }
            if (res.success && res.data != null) {
                String shortKey = res.data.keyId != null && res.data.keyId.length() > 12
                        ? res.data.keyId.substring(0, 12) + "..." : String.valueOf(res.data.keyId);
                binding.txtProfileDeviceStatus.setText(
                        res.data.status + " (" + res.data.trustLevel + ") • Key " + shortKey);
            } else {
                binding.txtProfileDeviceStatus.setText(R.string.status_device_none);
            }
        });

        binding.btnProfileRebind.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_profile_to_device_setup));

        binding.btnToggleLanguage.setOnClickListener(v -> {
            String next = "hi".equals(container.tokenStore.getLanguage()) ? "en" : "hi";
            container.tokenStore.setLanguage(next);
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next));
        });

        binding.btnProfileLogout.setOnClickListener(v -> container.authRepository.logout(() -> {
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
