package com.examledger.examinations;

import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ExaminationController {
  private final ExaminationService service;

  public ExaminationController(ExaminationService service) {
    this.service = service;
  }

  @GetMapping("/teacher/question-bank")
  Object bank(Authentication auth) {
    return service.questionBank(auth);
  }

  @PostMapping("/teacher/examinations/preview")
  Object preview(Authentication auth, @RequestBody ExaminationService.ImportRequest input) {
    return service.preview(auth, input);
  }

  @PostMapping("/teacher/examinations")
  Object create(Authentication auth, @RequestBody ExaminationService.ImportRequest input) {
    return service.create(auth, input);
  }

  @PostMapping("/teacher/examinations/{id}/publish")
  void publish(Authentication auth, @PathVariable UUID id) {
    service.publish(auth, id);
  }

  @GetMapping("/teacher/examinations")
  Object teacherList(Authentication auth) {
    return service.list(auth, true);
  }

  @GetMapping("/student/examinations")
  Object studentList(Authentication auth) {
    return service.list(auth, false);
  }

  @GetMapping("/student/attempts")
  Object history(Authentication auth) {
    return service.history(auth);
  }

  @PostMapping("/examinations/{version}/attempts")
  Object begin(Authentication auth, @PathVariable UUID version) {
    return service.begin(auth, version);
  }

  @GetMapping("/attempts/{id}")
  Object attempt(Authentication auth, @PathVariable UUID id) {
    return service.attempt(auth, id);
  }

  @PostMapping("/attempts/{id}/responses")
  Object save(
      Authentication auth,
      @PathVariable UUID id,
      @RequestBody ExaminationService.SaveRequest input) {
    return service.save(auth, id, input);
  }

  @PostMapping("/attempts/{id}/submit")
  Object submit(Authentication auth, @PathVariable UUID id) {
    return service.submit(auth, id);
  }

  @GetMapping("/attempts/{id}/result")
  Object result(Authentication auth, @PathVariable UUID id) {
    return service.result(auth, id);
  }
}
