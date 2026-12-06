package com.xnacro.hazri.server.course;

import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.IpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * REST controller for course creation, enrollment, roster management, and activation codes.
 */
@RestController
@RequestMapping("/api/v1/courses")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @GetMapping
    public List<CourseDtos.CourseResponse> list(Authentication authentication) {
        return courseService.listCourses(AuthenticatedUser.from(authentication));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public CourseDtos.CourseResponse create(
            @Valid @RequestBody CourseDtos.CreateCourseRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return courseService.createCourse(
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @GetMapping("/{id}")
    public CourseDtos.CourseResponse get(@PathVariable UUID id, Authentication authentication) {
        return courseService.getCourse(id, AuthenticatedUser.from(authentication));
    }

    @PostMapping("/{id}/students")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public CourseDtos.AddStudentResponse addStudent(
            @PathVariable UUID id,
            @Valid @RequestBody CourseDtos.AddStudentRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return courseService.addStudent(
                id,
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping(value = "/{id}/roster/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public CourseDtos.RosterImportResponse importCsvJson(
            @PathVariable UUID id,
            @Valid @RequestBody CourseDtos.ImportRosterJsonRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return courseService.importRosterCsv(
                id,
                request.csv(),
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping(value = "/{id}/roster/import", consumes = {MediaType.TEXT_PLAIN_VALUE, "text/csv"})
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public CourseDtos.RosterImportResponse importCsvPlain(
            @PathVariable UUID id,
            @RequestBody String csvText,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return courseService.importRosterCsv(
                id,
                csvText,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @PostMapping(value = "/{id}/roster/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public CourseDtos.RosterImportResponse importCsvMultipart(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) throws IOException {
        String csvText = new String(file.getBytes(), StandardCharsets.UTF_8);
        return courseService.importRosterCsv(
                id,
                csvText,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @GetMapping("/{id}/roster")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public List<CourseDtos.RosterEntryResponse> getRoster(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        return courseService.getRoster(id, AuthenticatedUser.from(authentication));
    }

    @GetMapping("/{id}/co-teachers")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public List<CourseDtos.CoTeacherResponse> listCoTeachers(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        return courseService.listCoTeachers(id, AuthenticatedUser.from(authentication));
    }

    @PostMapping("/{id}/co-teachers")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public CourseDtos.CoTeacherResponse addCoTeacher(
            @PathVariable UUID id,
            @Valid @RequestBody CourseDtos.AddCoTeacherRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        return courseService.addCoTeacher(
                id,
                request,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
    }

    @DeleteMapping("/{id}/co-teachers/{teacherId}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ResponseEntity<Void> removeCoTeacher(
            @PathVariable UUID id,
            @PathVariable UUID teacherId,
            Authentication authentication,
            HttpServletRequest httpRequest
    ) {
        courseService.removeCoTeacher(
                id,
                teacherId,
                AuthenticatedUser.from(authentication),
                IpResolver.resolveClientIp(httpRequest)
        );
        return ResponseEntity.noContent().build();
    }
}
