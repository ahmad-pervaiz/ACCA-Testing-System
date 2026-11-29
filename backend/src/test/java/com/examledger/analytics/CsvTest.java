package com.examledger.analytics;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CsvTest {
    @Test void escapesQuotesAndSpreadsheetFormulas(){assertEquals("\"' =1+1\"",AnalyticsController.csvCell(" =1+1"));assertEquals("\"a\"\"b,c\"",AnalyticsController.csvCell("a\"b,c"));assertEquals("\"\"",AnalyticsController.csvCell(null));}
}
