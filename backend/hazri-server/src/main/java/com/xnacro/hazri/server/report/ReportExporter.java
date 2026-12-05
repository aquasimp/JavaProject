package com.xnacro.hazri.server.report;

/**
 * Polymorphic strategy interface for exporting course attendance reports (§8).
 */
public interface ReportExporter {

    String format();

    String contentType();

    String fileExtension();

    byte[] export(ReportDtos.CourseSummaryResponse summary);
}
