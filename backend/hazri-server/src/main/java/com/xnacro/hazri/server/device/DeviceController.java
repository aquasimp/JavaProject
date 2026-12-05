package com.xnacro.hazri.server.device;

import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for hardware-attested device binding and teacher/admin device approvals (§7).
 */
@RestController
@RequestMapping("/api/v1/devices")
public class DeviceController {

    private final DeviceService deviceService;

    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @PostMapping("/challenge")
    @PreAuthorize("hasRole('STUDENT')")
    public DeviceDtos.DeviceChallengeResponse issueChallenge(
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return deviceService.issueChallenge(
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/bind")
    @PreAuthorize("hasRole('STUDENT')")
    public DeviceDtos.DeviceBindingResponse bind(
            @Valid @RequestBody DeviceDtos.BindDeviceRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return deviceService.bindDevice(
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public DeviceDtos.DeviceBindingResponse myDevice(Authentication authentication) {
        return deviceService.getMyDevice(AuthenticatedUser.from(authentication));
    }

    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public List<DeviceDtos.DeviceBindingResponse> pending(Authentication authentication) {
        return deviceService.listPending(AuthenticatedUser.from(authentication));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public DeviceDtos.DeviceBindingResponse approve(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return deviceService.approveDevice(
                id,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public DeviceDtos.DeviceBindingResponse reject(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return deviceService.rejectDevice(
                id,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }
}
