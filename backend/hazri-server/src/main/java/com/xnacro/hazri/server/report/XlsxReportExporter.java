package com.xnacro.hazri.server.report;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;

/**
 * Excel (.xlsx) attendance exporter backed by Apache POI (§8, §9).
 */
@Component
public class XlsxReportExporter implements ReportExporter {

    @Override
    public String format() {
        return "xlsx";
    }

    @Override
    public String contentType() {
        return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    }

    @Override
    public String fileExtension() {
        return "xlsx";
    }

    @Override
    public byte[] export(ReportDtos.CourseSummaryResponse summary) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Attendance Summary");
            Row header = sheet.createRow(0);
            String[] cols = {"Course", "Roll No", "Name", "Held", "Attended", "Present", "Late", "Excused", "Absent", "Pending", "Percentage", "Defaulter"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }

            int rowIdx = 1;
            for (ReportDtos.CourseStudentStat s : summary.students()) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(summary.courseCode() + " - " + summary.courseName());
                row.createCell(1).setCellValue(s.rollNo());
                row.createCell(2).setCellValue(s.fullName());
                row.createCell(3).setCellValue(s.heldSessions());
                row.createCell(4).setCellValue(s.attendedSessions());
                row.createCell(5).setCellValue(s.presentCount());
                row.createCell(6).setCellValue(s.lateCount());
                row.createCell(7).setCellValue(s.excusedCount());
                row.createCell(8).setCellValue(s.absentCount());
                row.createCell(9).setCellValue(s.pendingReviewCount());
                row.createCell(10).setCellValue(String.format(Locale.ROOT, "%.1f%%", s.percentage()));
                row.createCell(11).setCellValue(s.defaulter() ? "YES" : "NO");
            }

            Sheet trendSheet = workbook.createSheet("Session Trend");
            Row trendHeader = trendSheet.createRow(0);
            trendHeader.createCell(0).setCellValue("Session ID");
            trendHeader.createCell(1).setCellValue("Opened At (UTC)");
            trendHeader.createCell(2).setCellValue("Present");
            trendHeader.createCell(3).setCellValue("Late");
            trendHeader.createCell(4).setCellValue("Pending Review");
            trendHeader.createCell(5).setCellValue("Enrolled");
            trendHeader.createCell(6).setCellValue("Attendance %");

            int tIdx = 1;
            for (ReportDtos.SessionTrendPoint p : summary.trend()) {
                Row row = trendSheet.createRow(tIdx++);
                row.createCell(0).setCellValue(p.sessionId().toString());
                row.createCell(1).setCellValue(p.openedAt().toString());
                row.createCell(2).setCellValue(p.presentCount());
                row.createCell(3).setCellValue(p.lateCount());
                row.createCell(4).setCellValue(p.pendingReviewCount());
                row.createCell(5).setCellValue(p.totalEnrolled());
                row.createCell(6).setCellValue(String.format(Locale.ROOT, "%.1f%%", p.attendancePercentage()));
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate XLSX report", ex);
        }
    }
}
