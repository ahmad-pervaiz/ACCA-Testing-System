package com.examledger.examinations;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Accepts the original combined JSON and a separate array of answer-key records. */
public final class ExamImport {
  private ExamImport() {}

  public record Question(
      int number,
      String prompt,
      String imageUrl,
      String kind,
      Map<String, String> options,
      JsonNode answer,
      String explanation,
      BigDecimal marks,
      BigDecimal tolerance,
      String chapter,
      String topic) {}

  public record Exam(
      String title, int durationSeconds, BigDecimal passPercentage, List<Question> questions) {}

  public static Exam parse(JsonNode document, JsonNode answers) {
    require(document != null && document.isObject(), "An examination object is required");
    String title = document.path("mock_name").asText(document.path("title").asText("")).trim();
    require(
        !title.isEmpty() && title.length() <= 200, "A title of at most 200 characters is required");
    require(
        !document.has("time_limit_minutes")
            || document.path("time_limit_minutes").isIntegralNumber(),
        "Duration must be an integer");
    int minutes = document.path("time_limit_minutes").asInt(120);
    require(minutes >= 1 && minutes <= 480, "Duration must be between 1 and 480 minutes");
    BigDecimal pass = number(document.path("pass_percentage"), new BigDecimal("50"));
    require(
        pass.compareTo(BigDecimal.ZERO) >= 0 && pass.compareTo(new BigDecimal("100")) <= 0,
        "Invalid pass percentage");
    JsonNode source = document.path("questions");
    require(
        source.isArray() && source.size() > 0 && source.size() <= 1000,
        "Provide 1 to 1000 questions");
    boolean separate = answers != null && !answers.isNull();
    Map<Integer, JsonNode> keys = new HashMap<>();
    if (answers != null && !answers.isNull()) {
      JsonNode entries = answers.isArray() ? answers : answers.path("answers");
      require(entries.isArray(), "answers.json must contain an array or an answers array");
      for (JsonNode key : entries)
        require(
            keys.put(key.path("question_number").asInt(), key) == null, "Duplicate answer number");
    }
    List<Question> result = new ArrayList<>();
    Set<Integer> numbers = new HashSet<>();
    for (JsonNode q : source) {
      require(q.path("question_number").isIntegralNumber(), "Question number must be an integer");
      int n = q.path("question_number").asInt();
      require(n > 0 && numbers.add(n), "Question numbers must be unique positive integers");
      String prompt = q.path("question_text").asText("").trim();
      require(!prompt.isEmpty() && prompt.length() <= 50000, "Invalid question text");
      String image = q.path("image_url").asText("");
      if (!image.isBlank()) {
        try {
          java.net.URI uri = java.net.URI.create(image);
          require(
              "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null,
              "Question image must use an HTTPS URL");
        } catch (IllegalArgumentException e) {
          throw invalid("Invalid image URL");
        }
      }
      String kind = q.path("type").asText("SINGLE_CHOICE");
      require(
          Set.of("SINGLE_CHOICE", "MULTIPLE_CHOICE", "NUMERIC", "SHORT_TEXT").contains(kind),
          "Unsupported question type");
      Map<String, String> options = new LinkedHashMap<>();
      if (q.path("options").isObject())
        q.path("options")
            .fields()
            .forEachRemaining(e -> options.put(e.getKey(), e.getValue().asText()));
      else
        for (String letter : List.of("A", "B", "C", "D"))
          if (q.has("option_" + letter.toLowerCase(Locale.ROOT)))
            options.put(letter, q.path("option_" + letter.toLowerCase(Locale.ROOT)).asText());
      JsonNode key = separate ? keys.get(n) : q;
      require(key != null, "Missing answer key for question " + n);
      JsonNode answer = key.has("answer") ? key.get("answer") : key.get("correct_option");
      require(answer != null && !answer.isNull(), "Missing answer for question " + n);
      BigDecimal marks = number(q.path("marks"), new BigDecimal("2"));
      BigDecimal tolerance = number(key.path("numeric_tolerance"), BigDecimal.ZERO);
      require(
          marks.signum() > 0 && marks.compareTo(new BigDecimal("10000")) <= 0 && marks.scale() <= 2,
          "Invalid marks");
      require(
          tolerance.signum() >= 0
              && tolerance.compareTo(new BigDecimal("1000000")) <= 0
              && tolerance.scale() <= 6,
          "Invalid numeric tolerance");
      if (kind.endsWith("CHOICE")) {
        require(
            options.size() >= 2
                && options.size() <= 26
                && options.entrySet().stream()
                    .allMatch(
                        e ->
                            !e.getKey().isBlank()
                                && e.getKey().length() <= 16
                                && !e.getValue().isBlank()),
            "Provide 2 to 26 valid options");
        if (kind.equals("SINGLE_CHOICE"))
          require(
              answer.isTextual() && options.containsKey(answer.asText()),
              "Answer must refer to an option");
        else {
          require(
              answer.isArray() && !answer.isEmpty(),
              "Multiple-choice answer must be a nonempty array");
          Set<String> unique = new HashSet<>();
          for (JsonNode a : answer)
            require(
                a.isTextual() && options.containsKey(a.asText()) && unique.add(a.asText()),
                "Invalid multiple-choice answer");
        }
      } else if (kind.equals("NUMERIC")) {
        require(answer.isNumber() || answer.isTextual(), "Numeric answer required");
        try {
          BigDecimal numeric = new BigDecimal(answer.asText());
          require(
              answer.asText().length() <= 100 && Math.abs((long) numeric.scale()) <= 100,
              "Numeric answer is outside supported precision");
        } catch (NumberFormatException ex) {
          throw invalid("Numeric answer required");
        }
      } else require(answer.isTextual() && !answer.asText().isBlank(), "Text answer required");
      result.add(
          new Question(
              n,
              prompt,
              image.isBlank() ? null : image,
              kind,
              Map.copyOf(options),
              answer,
              key.path("explanation").asText(""),
              marks,
              tolerance,
              q.path("chapter").asText(null),
              q.path("topic").asText(null)));
    }
    require(
        !separate || keys.keySet().equals(numbers),
        "Answer keys must match question numbers exactly");
    result.sort(Comparator.comparingInt(Question::number));
    return new Exam(title, minutes * 60, pass, List.copyOf(result));
  }

  private static BigDecimal number(JsonNode value, BigDecimal fallback) {
    if (value.isMissingNode()) return fallback;
    require(value.isNumber(), "Expected a JSON number");
    return value.decimalValue();
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw invalid(message);
  }

  private static ResponseStatusException invalid(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
}
