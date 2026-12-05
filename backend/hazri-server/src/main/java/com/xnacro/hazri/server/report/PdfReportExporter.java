package com.xnacro.hazri.server.report;

import org.openpdf.text.Document;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.util.Locale;

/**
 * Printable PDF attendance summary exporter backed by OpenPDF (§8, §9).
 */
@Component
public class PdfReportExporter implements ReportExporter {

    @Override
    public String format() {
        return "pdf";
    }

    @Override
    public String contentType() {
        return "application/pdf";
    }

    @Override
    public String fileExtension() {
        return "pdf";
    }

    @Override
    public byte[] export(ReportDtos.CourseSummaryResponse summary) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate());
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 9);

            document.add(new Paragraph("Hazri Attendance Report — " + summary.courseCode() + " (" + summary.courseName() + ")", titleFont));
            document.add(new Paragraph("Closed sessions: " + summary.totalClosedSessions()
                    + " | Defaulter threshold: " + summary.thresholdPercent() + "%", subFont));
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{2.0f, 3.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.3f, 1.4f});
            table.setWidthPercentage(100f);

            String[] headers = {"Roll No", "Student Name", "Held", "Attended", "Present", "Late", "Excused", "Percent", "Defaulter"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
                table.addCell(cell);
            }

            for (ReportDtos.CourseStudentStat s : summary.students()) {
                table.addCell(new Phrase(s.rollNo(), cellFont));
                table.addCell(new Phrase(s.fullName(), cellFont));
                table.addCell(new Phrase(Integer.toString(s.heldSessions()), cellFont));
                table.addCell(new Phrase(Integer.toString(s.attendedSessions()), cellFont));
                table.addCell(new Phrase(Integer.toString(s.presentCount()), cellFont));
                table.addCell(new Phrase(Integer.toString(s.lateCount()), cellFont));
                table.addCell(new Phrase(Integer.toString(s.excusedCount()), cellFont));
                table.addCell(new Phrase(String.format(Locale.ROOT, "%.1f%%", s.percentage()), cellFont));
                table.addCell(new Phrase(s.defaulter() ? "YES" : "NO", cellFont));
            }

            document.add(table);
        } finally {
            document.close();
        }
        return out.toByteArray();
    }
}
