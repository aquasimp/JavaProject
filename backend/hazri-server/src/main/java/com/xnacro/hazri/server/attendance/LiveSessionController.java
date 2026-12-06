package com.xnacro.hazri.server.attendance;

import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.IpResolver;
import com.xnacro.hazri.server.session.ProjectorService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Teacher endpoints for live secrets, ETag-cached live monitor polling, pending reviews, and overrides (§7).
 */
@RestController
@RequestMapping("/api/v1/sessions/{id}")
public class LiveSessionController {

    private final AttendanceOperations attendanceService;
    private final ProjectorService projectorService;

    public LiveSessionController(AttendanceOperations attendanceService, ProjectorService projectorService) {
        this.attendanceService = attendanceService;
        this.projectorService = projectorService;
    }

    @GetMapping("/live-secrets")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ResponseEntity<AttendanceDtos.LiveSecretsResponse> liveSecrets(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        AttendanceDtos.LiveSecretsResponse body = attendanceService.getLiveSecrets(
                id, AuthenticatedUser.from(authentication));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Pragma", "no-cache")
                .body(body);
    }

    @GetMapping("/live")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ResponseEntity<AttendanceDtos.LiveMonitorResponse> liveMonitor(
            @PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch,
            Authentication authentication
    ) {
        AttendanceDtos.LiveMonitorSnapshot snapshot = attendanceService.getLiveMonitor(
                id, AuthenticatedUser.from(authentication));
        if (ifNoneMatch != null && ifNoneMatch.equals(snapshot.etag())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .eTag(snapshot.etag())
                    .build();
        }
        return ResponseEntity.ok()
                .eTag(snapshot.etag())
                .body(snapshot.response());
    }

    @PostMapping("/records/{studentId}/review")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public AttendanceDtos.LiveStudentRow review(
            @PathVariable UUID id,
            @PathVariable UUID studentId,
            @Valid @RequestBody AttendanceDtos.ReviewRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return attendanceService.reviewPending(
                id,
                studentId,
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/records/{studentId}/override")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public AttendanceDtos.LiveStudentRow override(
            @PathVariable UUID id,
            @PathVariable UUID studentId,
            @Valid @RequestBody AttendanceDtos.OverrideRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return attendanceService.overrideAttendance(
                id,
                studentId,
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @GetMapping("/qr-payload")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ResponseEntity<AttendanceDtos.QrPayloadResponse> qrPayload(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(projectorService.getQrPayload(id, AuthenticatedUser.from(authentication)));
    }

    @PostMapping("/projector-token")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public AttendanceDtos.ProjectorTokenResponse projectorToken(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return projectorService.issueProjectorToken(
                id,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }
}
