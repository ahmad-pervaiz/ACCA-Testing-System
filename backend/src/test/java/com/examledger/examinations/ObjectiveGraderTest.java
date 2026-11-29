package com.examledger.examinations;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ObjectiveGraderTest {
  final ObjectMapper json = new ObjectMapper();

  @Test
  void singleChoiceIsExact() throws Exception {
    assertTrue(
        ObjectiveGrader.correct(
            "SINGLE_CHOICE", json.readTree("\"B\""), json.readTree("\"B\""), BigDecimal.ZERO));
    assertFalse(
        ObjectiveGrader.correct(
            "SINGLE_CHOICE", json.readTree("\"A\""), json.readTree("\"B\""), BigDecimal.ZERO));
    assertFalse(
        ObjectiveGrader.correct("SINGLE_CHOICE", null, json.readTree("\"B\""), BigDecimal.ZERO));
  }

  @Test
  void multipleChoiceRequiresExactSetWithoutDuplicates() throws Exception {
    var expected = json.readTree("[\"A\",\"C\"]");
    assertTrue(
        ObjectiveGrader.correct(
            "MULTIPLE_CHOICE", json.readTree("[\"C\",\"A\"]"), expected, BigDecimal.ZERO));
    for (String value :
        new String[] {"[]", "[\"A\"]", "[\"A\",\"C\",\"A\"]", "[\"A\",\"B\",\"C\"]"})
      assertFalse(
          ObjectiveGrader.correct(
              "MULTIPLE_CHOICE", json.readTree(value), expected, BigDecimal.ZERO));
  }

  @Test
  void numericToleranceUsesDecimalArithmetic() throws Exception {
    var expected = json.readTree("10.50");
    assertTrue(
        ObjectiveGrader.correct(
            "NUMERIC", json.readTree("\"10.51\""), expected, new BigDecimal("0.01")));
    assertFalse(
        ObjectiveGrader.correct(
            "NUMERIC", json.readTree("10.511"), expected, new BigDecimal("0.01")));
    assertFalse(
        ObjectiveGrader.correct("NUMERIC", json.readTree("\"NaN\""), expected, BigDecimal.ZERO));
  }

  @Test
  void invalidArrayElementsCannotMatchAnOptionNamedInvalid() throws Exception {
    assertFalse(
        ObjectiveGrader.correct(
            "MULTIPLE_CHOICE",
            json.readTree("[123]"),
            json.readTree("[\"INVALID\"]"),
            BigDecimal.ZERO));
  }

  @Test
  void extremeNumericExponentsAreRejected() throws Exception {
    assertFalse(
        ObjectiveGrader.correct(
            "NUMERIC", json.readTree("\"1e2147483647\""), json.readTree("1"), BigDecimal.ZERO));
  }

  @Test
  void shortTextTrimsButRemainsCaseSensitive() throws Exception {
    assertTrue(
        ObjectiveGrader.correct(
            "SHORT_TEXT",
            json.readTree("\" Asset \""),
            json.readTree("\"Asset\""),
            BigDecimal.ZERO));
    assertFalse(
        ObjectiveGrader.correct(
            "SHORT_TEXT", json.readTree("\"asset\""), json.readTree("\"Asset\""), BigDecimal.ZERO));
  }
}
