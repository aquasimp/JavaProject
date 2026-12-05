package com.xnacro.hazri.server.common;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Extracts client IP safely (relying on framework forwarded-header handling when configured).
 */
public final class IpResolver {

    private IpResolver() {
    }

    public static String resolveClientIp(HttpServletRequest request) {
        if (request == null || request.getRemoteAddr() == null) {
            return "unknown";
        }
        return request.getRemoteAddr();
    }
}
