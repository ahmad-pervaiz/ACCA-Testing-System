package com.examledger.teachers;

import com.examledger.identity.AccessPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class TeacherProfileController {
  private final JdbcTemplate jdbc;
  private final AccessPolicy access;

  public TeacherProfileController(JdbcTemplate jdbc, AccessPolicy access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  public record Profile(
      @NotBlank @Size(max = 160) String fullName,
      @NotNull @Size(max = 10000) String biography,
      @NotNull @Size(max = 50) Set<UUID> subjectIds) {}

  @GetMapping("/teachers/{id}")
  public Map<String, Object> publicProfile(@PathVariable UUID id) {
    return profile(id, true);
  }

  @GetMapping("/teacher/profile")
  public Map<String, Object> own(Authentication auth) {
    return profile(access.require(auth, "TEACHER"), false);
  }

  @PostMapping("/teacher/profile")
  @Transactional
  public void update(Authentication auth, @Valid @RequestBody Profile input) {
    UUID id = access.require(auth, "TEACHER");
    jdbc.update(
        "update users set full_name=?,updated_at=now() where id=?", input.fullName().trim(), id);
    jdbc.update("update teacher_profiles set biography=? where user_id=?", input.biography(), id);
    jdbc.update("delete from teacher_subjects where teacher_id=?", id);
    for (UUID subject : input.subjectIds())
      jdbc.update("insert into teacher_subjects(teacher_id,subject_id) values (?,?)", id, subject);
  }

  private Map<String, Object> profile(UUID id, boolean publicOnly) {
    var rows =
        jdbc.queryForList(
            "select u.id,u.full_name,t.biography,t.verification_status from users u join"
                + " teacher_profiles t on t.user_id=u.id where u.id=? and u.status='ACTIVE'"
                + (publicOnly ? " and t.verification_status='APPROVED'" : ""),
            id);
    if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    var row = rows.getFirst();
    row.put(
        "subjects",
        jdbc.queryForList(
            "select s.id,s.code,s.name from teacher_subjects ts join subjects s on"
                + " s.id=ts.subject_id where ts.teacher_id=? order by s.code",
            id));
    return row;
  }
}
