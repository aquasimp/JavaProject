package com.xnacro.hazri.server.session;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Classroom projector OTP display endpoints gated by a short-lived signed token
 * and {@code hazri.features.projector-mode-enabled} (default false).
 */
@RestController
public class ProjectorController {

    private final ProjectorService projectorService;

    public ProjectorController(ProjectorService projectorService) {
        this.projectorService = projectorService;
    }

    @GetMapping(value = "/present/{id}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> presentPage(
            @PathVariable UUID id,
            @RequestParam("token") String token
    ) {
        ProjectorService.ProjectorViewData data = projectorService.readProjectorView(id, token);
        String safeCode = HtmlUtils.htmlEscape(data.courseCode());
        String safeName = HtmlUtils.htmlEscape(data.courseName());
        String safeOtp = HtmlUtils.htmlEscape(data.currentOtp());
        String encodedToken = URLEncoder.encode(token, StandardCharsets.UTF_8);

        String html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Hazri Classroom Display - %s</title>
                  <style>
                    body { font-family: system-ui, sans-serif; background: #0f172a; color: #f8fafc;
                           display: flex; flex-direction: column; align-items: center; justify-content: center;
                           min-height: 100vh; margin: 0; text-align: center; }
                    .course { font-size: 2rem; color: #94a3b8; margin-bottom: 1rem; }
                    .otp { font-size: 7rem; font-weight: 800; letter-spacing: 0.75rem; color: #38bdf8; }
                    .meta { font-size: 1.25rem; color: #cbd5e1; margin-top: 1.5rem; }
                  </style>
                </head>
                <body>
                  <div class="course">%s — %s</div>
                  <div id="otp" class="otp">%s</div>
                  <div id="meta" class="meta">Mode: %s | Valid until <span id="exp">%s</span></div>
                  <script>
                    async function pollOtp() {
                      try {
                        const res = await fetch('/present/%s/otp?token=%s', { cache: 'no-store' });
                        if (!res.ok) return;
                        const d = await res.json();
                        document.getElementById('otp').textContent = d.currentOtp;
                        document.getElementById('exp').textContent = d.validUntil;
                      } catch (_) {}
                    }
                    setInterval(pollOtp, 2000);
                  </script>
                </body>
                </html>
                """.formatted(
                safeCode,
                safeCode,
                safeName,
                safeOtp,
                data.otpMode().name(),
                HtmlUtils.htmlEscape(String.valueOf(data.validUntil())),
                id,
                encodedToken
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .body(html);
    }

    @GetMapping(value = "/present/{id}/otp", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ProjectorService.ProjectorViewData> presentOtpJson(
            @PathVariable UUID id,
            @RequestParam("token") String token
    ) {
        ProjectorService.ProjectorViewData data = projectorService.readProjectorView(id, token);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .body(data);
    }
}
