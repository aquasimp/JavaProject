package com.xnacro.hazri.core.csv;

/**
 * Hand-written RFC 4180 CSV formatter with OWASP formula-injection protection (§9).
 */
public final class CsvEscaper {

    private CsvEscaper() {
    }

    /**
     * Escapes a single CSV cell and prefixes dangerous leading formula characters with a single quote.
     */
    public static String escapeCell(String raw) {
        if (raw == null) {
            return "";
        }
        String safe = raw;
        if (!safe.isEmpty()) {
            char first = safe.charAt(0);
            String trimmed = safe.stripLeading();
            char firstNonSpace = trimmed.isEmpty() ? '\0' : trimmed.charAt(0);
            if (isFormulaTrigger(first) || isFormulaTrigger(firstNonSpace)) {
                safe = "'" + safe;
            }
        }
        boolean needsQuotes = safe.indexOf(',') >= 0
                || safe.indexOf('"') >= 0
                || safe.indexOf('\n') >= 0
                || safe.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return safe;
        }
        return '"' + safe.replace("\"", "\"\"") + '"';
    }

    /**
     * Formats an entire CSV row from variable arguments.
     */
    public static String toCsvRow(String... cells) {
        if (cells == null || cells.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCell(cells[i]));
        }
        return sb.toString();
    }

    private static boolean isFormulaTrigger(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r';
    }
}
