package com.xnacro.hazri.server.attendance;

import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Student endpoints for requesting attendance challenges and submitting signed attendance envelopes (§7).
 */
@RestController
@RequestMapping("/api/v1/sessions/{id}/attendance")
public class AttendanceController {

    private final AttendanceOperations attendanceService;

    public AttendanceController(AttendanceOperations attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/challenge")
    @PreAuthorize("hasRole('STUDENT')")
    public AttendanceDtos.AttendanceChallengeResponse challenge(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return attendanceService.issueChallenge(
                id,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public AttendanceDtos.MarkAttendanceResponse mark(
            @PathVariable UUID id,
            @Valid @RequestBody AttendanceDtos.SignedEnvelopeRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return attendanceService.submitAttendance(
                id,
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }
}
