package com.xnacro.hazri.ui.teacher;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.xnacro.hazri.AppContainer;
import com.xnacro.hazri.HazriApp;
import com.xnacro.hazri.data.remote.dto.DeviceDtos;
import com.xnacro.hazri.databinding.FragmentDeviceApprovalsBinding;
import com.xnacro.hazri.databinding.ItemDeviceApprovalBinding;

import java.util.List;

/**
 * Teacher review queue for pending student device-binding / hardware-key changes (§5.5, §10.3).
 */
public class DeviceApprovalsFragment extends Fragment {

    private FragmentDeviceApprovalsBinding binding;
    private AppContainer container;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentDeviceApprovalsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        container = ((HazriApp) requireActivity().getApplication()).container();
        binding.approvalsRefresh.setOnRefreshListener(this::loadPending);
        loadPending();
    }

    private void loadPending() {
        binding.approvalsRefresh.setRefreshing(true);
        container.deviceRepository.listPendingApprovals(res -> {
            if (!isAdded() || binding == null) {
                return;
            }
            binding.approvalsRefresh.setRefreshing(false);
            if (!res.success || res.data == null) {
                Toast.makeText(requireContext(), res.errorMessage, Toast.LENGTH_LONG).show();
                return;
            }
            renderList(res.data);
        });
    }

    private void renderList(List<DeviceDtos.DeviceBindingResponse> list) {
        binding.pendingDevicesContainer.removeAllViews();
        if (list.isEmpty()) {
            binding.txtNoPendingDevices.setVisibility(View.VISIBLE);
            return;
        }
        binding.txtNoPendingDevices.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (DeviceDtos.DeviceBindingResponse dev : list) {
            ItemDeviceApprovalBinding card = ItemDeviceApprovalBinding.inflate(
                    inflater, binding.pendingDevicesContainer, false);
            card.txtApprovalStudent.setText(
                    (dev.rollNo != null ? dev.rollNo : dev.studentId) + " — "
                            + (dev.studentName != null ? dev.studentName : ""));
            String fallback = dev.credentialFallback ? "PIN/Pattern Fallback" : "Strong Biometric";
            card.txtApprovalMeta.setText(
                    dev.deviceModel + " • " + dev.osVersion + "\n"
                            + "Trust: " + dev.trustLevel + " • " + fallback);
            card.btnApproveDevice.setOnClickListener(v -> decide(dev.id, true));
            card.btnRejectDevice.setOnClickListener(v -> decide(dev.id, false));
            binding.pendingDevicesContainer.addView(card.getRoot());
        }
    }

    private void decide(String id, boolean approve) {
        binding.approvalsRefresh.setRefreshing(true);
        container.deviceRepository.decideDevice(id, approve, res -> {
            if (!isAdded()) {
                return;
            }
            Toast.makeText(requireContext(),
                    res.success ? (approve ? "Device approved" : "Device rejected") : res.errorMessage,
                    Toast.LENGTH_SHORT).show();
            loadPending();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
