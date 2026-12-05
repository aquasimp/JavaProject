package com.xnacro.hazri.server.admin;

import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Administrator endpoints for user provisioning, security settings, and hash-chained audit verification (§7).
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @PostMapping(value = "/users/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AdminDtos.ImportUsersResponse importTeachersJson(
            @Valid @RequestBody AdminDtos.ImportUsersRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return adminService.importTeachers(
                request.csv(),
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping(value = "/users/import", consumes = {MediaType.TEXT_PLAIN_VALUE, "text/csv"})
    public AdminDtos.ImportUsersResponse importTeachersPlain(
            @RequestBody String csvText,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return adminService.importTeachers(
                csvText,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping(value = "/users/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AdminDtos.ImportUsersResponse importTeachersMultipart(
            @RequestParam("file") MultipartFile file,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) throws IOException {
        return adminService.importTeachers(
                new String(file.getBytes(), StandardCharsets.UTF_8),
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @GetMapping("/settings")
    public AdminDtos.SystemSettingsResponse getSettings() {
        return adminService.getSettings();
    }

    @PutMapping("/settings")
    public AdminDtos.SystemSettingsResponse updateSettings(
            @Valid @RequestBody AdminDtos.UpdateSettingsRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return adminService.updateSettings(
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @GetMapping("/audit")
    public List<AdminDtos.AuditEntryResponse> recentAudit() {
        return adminService.recentAuditEntries();
    }

    @GetMapping("/audit/verify")
    public AuditService.AuditVerificationResponse verifyAudit() {
        return adminService.verifyAuditChain();
    }
}
