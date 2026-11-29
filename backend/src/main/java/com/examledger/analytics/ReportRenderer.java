package com.examledger.analytics;

import java.io.*;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class ReportRenderer {
  private ReportRenderer() {}

  private static final List<String> KEYS =
      List.of(
          "title",
          "full_name",
          "marks_obtained",
          "total_marks",
          "percentage",
          "passed",
          "submitted_at");
  private static final List<String> LABELS =
      List.of("Examination", "Student", "Marks", "Total", "Percentage", "Passed", "Submitted at");

  public static byte[] excel(List<Map<String, Object>> rows) throws IOException {
    try (var workbook = new XSSFWorkbook();
        var output = new ByteArrayOutputStream()) {
      var sheet = workbook.createSheet("Results");
      var header = sheet.createRow(0);
      for (int i = 0; i < LABELS.size(); i++) {
        header.createCell(i).setCellValue(LABELS.get(i));
        sheet.setColumnWidth(i, (i < 2 ? 35 : 22) * 256);
      }
      int position = 1;
      for (var row : rows) {
        var target = sheet.createRow(position++);
        for (int i = 0; i < KEYS.size(); i++) {
          Object value = row.get(KEYS.get(i));
          var cell = target.createCell(i);
          if (value instanceof Number number) cell.setCellValue(number.doubleValue());
          else if (value instanceof Boolean bool) cell.setCellValue(bool);
          else cell.setCellValue(value == null ? "" : value.toString());
        }
      }
      sheet.createFreezePane(0, 1);
      workbook.write(output);
      return output.toByteArray();
    }
  }

  public static byte[] pdf(List<Map<String, Object>> rows) throws IOException {
    try (var document = new PDDocument();
        var output = new ByteArrayOutputStream();
        var fontStream = ReportRenderer.class.getResourceAsStream("/fonts/DejaVuSans.ttf")) {
      var font = PDType0Font.load(document, Objects.requireNonNull(fontStream));
      List<String> lines = new ArrayList<>();
      lines.add("ExamLedger — Examination results");
      lines.add("Learn. Practice. Achieve.");
      lines.add("");
      for (var row : rows) {
        for (int i = 0; i < KEYS.size(); i++) {
          String text = LABELS.get(i) + ": " + Objects.toString(row.get(KEYS.get(i)), "—");
          wrap(text.replaceAll("[\\p{Cntrl}]", " "), font, lines);
        }
        lines.add("");
      }
      if (rows.isEmpty()) lines.add("No completed results.");
      for (int offset = 0; offset < lines.size(); offset += 45) {
        var page = new PDPage();
        document.addPage(page);
        try (var content = new PDPageContentStream(document, page)) {
          content.beginText();
          content.setFont(font, 10);
          content.setLeading(15);
          content.newLineAtOffset(45, 745);
          for (String line : lines.subList(offset, Math.min(offset + 45, lines.size()))) {
            content.showText(line);
            content.newLine();
          }
          content.endText();
        }
      }
      document.save(output);
      return output.toByteArray();
    }
  }

  private static void wrap(String text, PDType0Font font, List<String> lines) throws IOException {
    StringBuilder line = new StringBuilder();
    for (int code : text.codePoints().toArray()) {
      String glyph = new String(Character.toChars(code));
      // Fail explicitly for unsupported glyphs rather than silently corrupting names.
      if (font.getStringWidth(line + glyph) / 1000 * 10 > 510) {
        lines.add(line.toString());
        line.setLength(0);
      }
      line.append(glyph);
    }
    lines.add(line.toString());
  }
}
