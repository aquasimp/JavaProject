package com.xnacro.hazri.server.report;

import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for student self-reports, bunk calculator, teacher analytics, defaulters, and exports (§7).
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/students/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ReportDtos.StudentReportResponse myReport(Authentication authentication) {
        return reportService.studentReport(AuthenticatedUser.from(authentication));
    }

    @GetMapping("/students/me/bunk-calculator")
    @PreAuthorize("hasRole('STUDENT')")
    public ReportDtos.BunkCalculatorResponse bunkCalculator(
            @RequestParam UUID courseId,
            Authentication authentication
    ) {
        return reportService.bunkCalculator(courseId, AuthenticatedUser.from(authentication));
    }

    @GetMapping("/courses/{id}/summary")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ReportDtos.CourseSummaryResponse courseSummary(
            @PathVariable UUID id,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Integer threshold,
            Authentication authentication
    ) {
        return reportService.courseSummary(id, from, to, threshold, AuthenticatedUser.from(authentication));
    }

    @GetMapping("/courses/{id}/defaulters")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public List<ReportDtos.CourseStudentStat> defaulters(
            @PathVariable UUID id,
            @RequestParam(required = false) Integer threshold,
            Authentication authentication
    ) {
        return reportService.defaulters(id, threshold, AuthenticatedUser.from(authentication));
    }

    @GetMapping("/courses/{id}/export")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ResponseEntity<byte[]> export(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        ReportService.ExportedFile exported = reportService.exportCourseReport(
                id,
                format,
                from,
                to,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(exported.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(exported.fileName(), StandardCharsets.UTF_8)
                .build());
        return ResponseEntity.ok().headers(headers).body(exported.bytes());
    }
}
