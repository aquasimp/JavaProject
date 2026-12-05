package com.xnacro.hazri.server.report;

import com.xnacro.hazri.core.exception.ValidationException;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Factory selecting the matching {@link ReportExporter} implementation for the requested format (§8).
 */
@Component
public class ReportExporterFactory {

    private final Map<String, ReportExporter> exportersByFormat = new HashMap<>();

    public ReportExporterFactory(List<ReportExporter> exporters) {
        for (ReportExporter exporter : exporters) {
            exportersByFormat.put(exporter.format().toLowerCase(Locale.ROOT), exporter);
        }
    }

    public ReportExporter get(String format) {
        String key = format == null ? "csv" : format.trim().toLowerCase(Locale.ROOT);
        ReportExporter exporter = exportersByFormat.get(key);
        if (exporter == null) {
            throw new ValidationException("Unsupported export format '" + format + "'. Allowed: csv, xlsx, pdf");
        }
        return exporter;
    }
}
