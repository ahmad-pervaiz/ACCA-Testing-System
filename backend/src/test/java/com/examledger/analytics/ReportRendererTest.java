package com.examledger.analytics;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ReportRendererTest {
  @Test
  void excelPreservesTextAndDoesNotCreateFormulaCells() throws Exception {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("title", "=1+1");
    row.put("full_name", "Zoë");
    row.put("percentage", 75);
    try (var workbook =
        new XSSFWorkbook(new ByteArrayInputStream(ReportRenderer.excel(List.of(row))))) {
      assertEquals(CellType.STRING, workbook.getSheetAt(0).getRow(1).getCell(0).getCellType());
      assertEquals("=1+1", workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
      assertEquals("Zoë", workbook.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
    }
  }

  @Test
  void pdfPaginatesAndContainsResultText() throws Exception {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (int i = 0; i < 20; i++)
      rows.add(Map.of("title", "Accounting " + i, "full_name", "Zoë", "percentage", 75));
    try (var document = Loader.loadPDF(ReportRenderer.pdf(rows))) {
      assertTrue(document.getNumberOfPages() > 1);
      String text = new PDFTextStripper().getText(document);
      assertTrue(text.contains("Accounting 19"));
      assertTrue(text.contains("Zoë"));
    }
  }
}
