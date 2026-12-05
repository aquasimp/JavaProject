package com.xnacro.hazri.server.report;

import com.xnacro.hazri.core.csv.CsvEscaper;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Hand-written formula-injection-safe CSV exporter (§9).
 */
@Component
public class CsvReportExporter implements ReportExporter {

    @Override
    public String format() {
        return "csv";
    }

    @Override
    public String contentType() {
        return "text/csv; charset=UTF-8";
    }

    @Override
    public String fileExtension() {
        return "csv";
    }

    @Override
    public byte[] export(ReportDtos.CourseSummaryResponse summary) {
        StringBuilder sb = new StringBuilder();
        sb.append(CsvEscaper.toCsvRow(
                "Course Code", "Course Name", "Roll No", "Student Name",
                "Held", "Attended", "Present", "Late", "Excused", "Absent", "Pending Review", "Percentage", "Defaulter"
        )).append('\n');

        for (ReportDtos.CourseStudentStat s : summary.students()) {
            sb.append(CsvEscaper.toCsvRow(
                    summary.courseCode(),
                    summary.courseName(),
                    s.rollNo(),
                    s.fullName(),
                    Integer.toString(s.heldSessions()),
                    Integer.toString(s.attendedSessions()),
                    Integer.toString(s.presentCount()),
                    Integer.toString(s.lateCount()),
                    Integer.toString(s.excusedCount()),
                    Integer.toString(s.absentCount()),
                    Integer.toString(s.pendingReviewCount()),
                    String.format(Locale.ROOT, "%.1f%%", s.percentage()),
                    s.defaulter() ? "YES" : "NO"
            )).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
}
