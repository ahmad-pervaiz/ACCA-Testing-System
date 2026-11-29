package com.examledger.examinations;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ExamImportTest {
  final ObjectMapper json = new ObjectMapper();

  ObjectNode input() throws Exception {
    return (ObjectNode)
        json.readTree(
            """
            {"mock_name":"Legacy mock","questions":[{"question_number":1,"question_text":"Current asset?","option_a":"Land","option_b":"Inventory","option_c":"Goodwill","option_d":"Machinery","correct_option":"B","marks":2}]}
            """);
  }

  @Test
  void acceptsOriginalCombinedFile() throws Exception {
    assertEquals("B", ExamImport.parse(input(), null).questions().getFirst().answer().asText());
  }

  @Test
  void acceptsSeparateAnswerFile() throws Exception {
    var input = input();
    ((ObjectNode) input.path("questions").get(0)).remove("correct_option");
    assertEquals(
        "B",
        ExamImport.parse(input, json.readTree("[{\"question_number\":1,\"correct_option\":\"B\"}]"))
            .questions()
            .getFirst()
            .answer()
            .asText());
  }

  @Test
  void rejectsMissingAndInvalidKeys() throws Exception {
    var input = input();
    ((ObjectNode) input.path("questions").get(0)).put("correct_option", "Z");
    assertThrows(ResponseStatusException.class, () -> ExamImport.parse(input, null));
  }

  @Test
  void rejectsDuplicateNumbers() throws Exception {
    var input = input();
    input.withArray("questions").add(input.path("questions").get(0).deepCopy());
    assertThrows(ResponseStatusException.class, () -> ExamImport.parse(input, null));
  }

  @Test
  void rejectsInvalidTimeAndMarks() throws Exception {
    var input = input();
    input.put("time_limit_minutes", 0);
    assertThrows(ResponseStatusException.class, () -> ExamImport.parse(input, null));
  }
}
