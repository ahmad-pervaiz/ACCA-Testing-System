package com.examledger.examinations;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.*;

/** Pure deterministic grading; answer keys are only supplied by trusted server storage. */
public final class ObjectiveGrader {
  private ObjectiveGrader() {}

  public static boolean correct(
      String kind, JsonNode given, JsonNode expected, BigDecimal tolerance) {
    if (given == null || given.isNull() || expected == null || expected.isNull()) return false;
    return switch (kind) {
      case "SINGLE_CHOICE" ->
          given.isTextual()
              && expected.isTextual()
              && given.textValue().equals(expected.textValue());
      case "MULTIPLE_CHOICE" ->
          given.isArray()
              && expected.isArray()
              && allText(given)
              && allText(expected)
              && !given.isEmpty()
              && choices(given).equals(choices(expected))
              && choices(given).size() == given.size();
      case "NUMERIC" -> numeric(given, expected, tolerance);
      case "SHORT_TEXT" ->
          given.isTextual()
              && expected.isTextual()
              && given.textValue().trim().equals(expected.textValue().trim());
      default -> throw new IllegalArgumentException("Unsupported question type");
    };
  }

  private static boolean allText(JsonNode value) {
    for (JsonNode item : value) if (!item.isTextual()) return false;
    return true;
  }

  private static Set<String> choices(JsonNode value) {
    Set<String> result = new HashSet<>();
    for (JsonNode item : value) {
      result.add(item.textValue());
    }
    return result;
  }

  private static boolean numeric(JsonNode given, JsonNode expected, BigDecimal tolerance) {
    if (!(given.isNumber() || given.isTextual()) || !(expected.isNumber() || expected.isTextual()))
      return false;
    try {
      if (given.asText().length() > 100 || expected.asText().length() > 100) return false;
      BigDecimal a = new BigDecimal(given.asText()), b = new BigDecimal(expected.asText());
      if (Math.abs((long) a.scale()) > 100 || Math.abs((long) b.scale()) > 100) return false;
      return a.subtract(b).abs().compareTo(tolerance) <= 0;
    } catch (NumberFormatException ex) {
      return false;
    }
  }
}
