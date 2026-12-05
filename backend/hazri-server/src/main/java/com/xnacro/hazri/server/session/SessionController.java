package com.xnacro.hazri.server.session;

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
 * REST endpoints for teacher session lifecycle and student active-session discovery.
 */
@RestController
@RequestMapping("/api/v1")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/sessions")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public SessionDtos.TeacherSessionResponse open(
            @Valid @RequestBody SessionDtos.OpenSessionRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return sessionService.openSession(
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @GetMapping("/courses/{courseId}/sessions")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public List<SessionDtos.TeacherSessionResponse> listForCourse(
            @PathVariable UUID courseId,
            Authentication authentication
    ) {
        return sessionService.listCourseSessions(courseId, AuthenticatedUser.from(authentication));
    }

    @GetMapping("/sessions/{id}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public SessionDtos.TeacherSessionResponse get(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        return sessionService.getTeacherSession(id, AuthenticatedUser.from(authentication));
    }

    @GetMapping("/sessions/active")
    @PreAuthorize("hasRole('STUDENT')")
    public List<SessionDtos.ActiveStudentSessionResponse> activeForStudent(Authentication authentication) {
        return sessionService.listActiveStudentSessions(AuthenticatedUser.from(authentication));
    }

    @PostMapping("/sessions/{id}/close")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public SessionDtos.TeacherSessionResponse close(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return sessionService.closeSession(
                id,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/sessions/{id}/extend")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public SessionDtos.TeacherSessionResponse extend(
            @PathVariable UUID id,
            @Valid @RequestBody SessionDtos.ExtendSessionRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return sessionService.extendSession(
                id,
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/sessions/{id}/cancel")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public SessionDtos.TeacherSessionResponse cancel(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return sessionService.cancelSession(
                id,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping("/sessions/{id}/regenerate-static")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public SessionDtos.TeacherSessionResponse regenerateStatic(
            @PathVariable UUID id,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        AuthenticatedUser principal = AuthenticatedUser.from(authentication);
        sessionService.regenerateStaticCode(id, principal, IpResolver.resolveClientIp(httpRequest));
        return sessionService.getTeacherSession(id, principal);
    }
}
