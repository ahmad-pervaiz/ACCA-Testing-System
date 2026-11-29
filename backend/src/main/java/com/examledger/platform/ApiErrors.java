package com.examledger.platform;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class ApiErrors {
  @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
  ResponseEntity<ProblemDetail> expected(
      org.springframework.web.server.ResponseStatusException error) {
    return ResponseEntity.status(error.getStatusCode())
        .body(
            ProblemDetail.forStatusAndDetail(
                error.getStatusCode(),
                error.getReason() == null ? "Request could not be completed." : error.getReason()));
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ProblemDetail> authentication() {
    return ResponseEntity.status(401)
        .body(
            ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "Invalid credentials or account not yet verified."));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> validation() {
    return ResponseEntity.badRequest()
        .body(
            ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Check the supplied fields."));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ProblemDetail> conflict() {
    return ResponseEntity.status(409)
        .body(
            ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "This operation conflicts with an existing record."));
  }
}
