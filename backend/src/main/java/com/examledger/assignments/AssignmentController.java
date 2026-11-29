package com.examledger.assignments;

import com.examledger.identity.AccessPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/assignments")
public class AssignmentController {
  private final JdbcTemplate jdbc;
  private final AccessPolicy access;

  public AssignmentController(JdbcTemplate jdbc, AccessPolicy access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  public record Input(
      @NotNull UUID classroomId,
      @NotBlank @Size(max = 200) String title,
      @NotBlank @Size(max = 50000) String instructions,
      @NotNull Instant dueAt) {}

  public record Submission(@NotBlank @Size(max = 100000) String text) {}

  public record Feedback(@NotBlank @Size(max = 20000) String feedback) {}

  @PostMapping
  @Transactional
  public Map<String, UUID> create(Authentication auth, @Valid @RequestBody Input input) {
    UUID teacher = access.teacher(auth);
    access.ownClassroom(input.classroomId(), teacher);
    if (!input.dueAt().isAfter(Instant.now()))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Due time must be in the future");
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into assignments(id,teacher_id,classroom_id,title,instructions,due_at) values"
            + " (?,?,?,?,?,?)",
        id,
        teacher,
        input.classroomId(),
        input.title(),
        input.instructions(),
        Timestamp.from(input.dueAt()));
    return Map.of("id", id);
  }

  @GetMapping("/teacher")
  public Object teacher(Authentication auth) {
    return jdbc.queryForList(
        "select * from assignments where teacher_id=? order by due_at", access.teacher(auth));
  }

  @GetMapping("/student")
  public Object student(Authentication auth) {
    return jdbc.queryForList(
        "select a.id,a.title,a.instructions,a.due_at,(a.due_at<=now()) as"
            + " closed,s.submitted_at,s.feedback from assignments a join enrollments e on"
            + " e.classroom_id=a.classroom_id and e.status='APPROVED' left join"
            + " assignment_submissions s on s.assignment_id=a.id and s.student_id=e.student_id"
            + " where e.student_id=? order by a.due_at",
        access.require(auth, "STUDENT"));
  }

  @PostMapping("/{id}/submit")
  @Transactional
  public void submit(
      Authentication auth, @PathVariable UUID id, @Valid @RequestBody Submission input) {
    UUID student = access.require(auth, "STUDENT");
    var rows =
        jdbc.queryForList(
            "select a.id from assignments a join enrollments e on e.classroom_id=a.classroom_id"
                + " where a.id=? and e.student_id=? and e.status='APPROVED' and a.due_at>now() for"
                + " update of a",
            id,
            student);
    if (rows.isEmpty())
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Assignment is closed or unavailable");
    jdbc.update(
        "insert into assignment_submissions(id,assignment_id,student_id,text) values (?,?,?,?) on"
            + " conflict(assignment_id,student_id) do nothing",
        UUID.randomUUID(),
        id,
        student,
        input.text());
  }

  @GetMapping("/{id}/submissions")
  public Object submissions(Authentication auth, @PathVariable UUID id) {
    owned(auth, id);
    return jdbc.queryForList(
        "select s.id,s.student_id,u.full_name,s.text,s.submitted_at,s.feedback from"
            + " assignment_submissions s join users u on u.id=s.student_id where s.assignment_id=?"
            + " order by s.submitted_at",
        id);
  }

  @PostMapping("/{id}/submissions/{submissionId}/feedback")
  @Transactional
  public void feedback(
      Authentication auth,
      @PathVariable UUID id,
      @PathVariable UUID submissionId,
      @Valid @RequestBody Feedback input) {
    UUID teacher = owned(auth, id);
    if (jdbc.update(
            "update assignment_submissions set feedback=?,graded_by=? where id=? and"
                + " assignment_id=?",
            input.feedback(),
            teacher,
            submissionId,
            id)
        != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  private UUID owned(Authentication auth, UUID id) {
    UUID teacher = access.teacher(auth);
    if (!Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from assignments where id=? and teacher_id=?)",
            Boolean.class,
            id,
            teacher))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return teacher;
  }
}
