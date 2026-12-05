package com.xnacro.hazri.server.common;

import com.xnacro.hazri.core.exception.AuthorizationException;
import com.xnacro.hazri.core.exception.ConflictException;
import com.xnacro.hazri.core.exception.HazriException;
import com.xnacro.hazri.core.exception.ValidationException;
import com.xnacro.hazri.core.exception.VerificationException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.UUID;

/**
 * Centralized RFC 7807 Problem Details exception handler (§7 & §9).
 * Emits stable machine-readable {@code code} and {@code traceId} without leaking internals.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ValidationException.class)
    public ProblemDetail handleValidation(ValidationException ex, HttpServletRequest req) {
        return problem(HttpStatus.BAD_REQUEST, codeOf(ex, "VALIDATION_ERROR"), ex.getMessage(), req);
    }

    @ExceptionHandler(AuthorizationException.class)
    public ProblemDetail handleAuthorization(AuthorizationException ex, HttpServletRequest req) {
        return problem(HttpStatus.FORBIDDEN, codeOf(ex, "FORBIDDEN"), ex.getMessage(), req);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleSpringDenied(AccessDeniedException ex, HttpServletRequest req) {
        return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied", req);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex, HttpServletRequest req) {
        return problem(HttpStatus.CONFLICT, codeOf(ex, "CONFLICT"), ex.getMessage(), req);
    }

    @ExceptionHandler(VerificationException.class)
    public ProblemDetail handleVerification(VerificationException ex, HttpServletRequest req) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, codeOf(ex, "VERIFICATION_FAILED"), ex.getMessage(), req);
    }

    @ExceptionHandler(HazriException.class)
    public ProblemDetail handleDomain(HazriException ex, HttpServletRequest req) {
        return problem(HttpStatus.BAD_REQUEST, codeOf(ex, "DOMAIN_ERROR"), ex.getMessage(), req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleBeanValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .orElse("Request validation failed");
        return problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail, req);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest req) {
        return problem(HttpStatus.BAD_REQUEST, "MALFORMED_JSON",
                "Malformed JSON or unknown field in request payload", req);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegrity(DataIntegrityViolationException ex, HttpServletRequest req) {
        return problem(HttpStatus.CONFLICT, "DATA_CONFLICT", "Operation conflicts with existing data", req);
    }

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException ex, HttpServletRequest req) {
        return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage(), req);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest req) {
        String traceId = resolveTraceId(req);
        log.error("Unhandled server error traceId={}", traceId, ex);
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred"
        );
        detail.setType(URI.create("about:blank"));
        detail.setProperty("code", "INTERNAL_ERROR");
        detail.setProperty("traceId", traceId);
        return detail;
    }

    private static ProblemDetail problem(HttpStatus status, String code, String message, HttpServletRequest req) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setType(URI.create("about:blank"));
        detail.setProperty("code", code);
        detail.setProperty("traceId", resolveTraceId(req));
        return detail;
    }

    private static String codeOf(HazriException ex, String fallback) {
        return ex.getReasonCode() != null ? ex.getReasonCode().name() : fallback;
    }

    private static String resolveTraceId(HttpServletRequest req) {
        String hdr = req != null ? req.getHeader("X-Request-Id") : null;
        return (hdr != null && !hdr.isBlank()) ? hdr : UUID.randomUUID().toString();
    }
}
