package com.examledger.assignments;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "EXAMLEDGER_DB_TESTS", matches = "true")
class AssignmentIntegrationTest {
  @Autowired AssignmentController assignments;
  @Autowired JdbcTemplate jdbc;

  private Authentication account(String role) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into users(id,email,full_name,status,email_verified_at) values"
            + " (?,?,?,'ACTIVE',now())",
        id,
        id + "@example.test",
        "Fixture");
    jdbc.update("insert into user_roles(user_id,role) values (?,?)", id, role);
    if (role.equals("TEACHER"))
      jdbc.update(
          "insert into teacher_profiles(user_id,verification_status) values (?,'APPROVED')", id);
    else jdbc.update("insert into student_profiles(user_id) values (?)", id);
    return new UsernamePasswordAuthenticationToken(id.toString(), "", List.of());
  }

  @Test
  void ownershipDeadlineAndDuplicateSubmissionAreEnforced() {
    var owner = account("TEACHER");
    var outsider = account("TEACHER");
    var student = account("STUDENT");
    UUID qualification = UUID.randomUUID(),
        subject = UUID.randomUUID(),
        classroom = UUID.randomUUID();
    jdbc.update(
        "insert into qualifications(id,name) values (?,?)",
        qualification,
        qualification.toString());
    jdbc.update(
        "insert into subjects(id,qualification_id,code,name) values (?,?,?,?)",
        subject,
        qualification,
        "FA",
        "Accounting");
    jdbc.update(
        "insert into classrooms(id,teacher_id,subject_id,name,batch) values (?,?,?,?,?)",
        classroom,
        UUID.fromString(owner.getName()),
        subject,
        "Class",
        "Batch");
    jdbc.update(
        "insert into enrollments(classroom_id,student_id,status) values (?,?,'APPROVED')",
        classroom,
        UUID.fromString(student.getName()));
    UUID id =
        assignments
            .create(
                owner,
                new AssignmentController.Input(
                    classroom, "Assignment", "Explain assets", Instant.now().plusSeconds(3600)))
            .get("id");
    assignments.submit(student, id, new AssignmentController.Submission("Original answer"));
    assignments.submit(student, id, new AssignmentController.Submission("Retry"));
    assertEquals(
        "Original answer",
        jdbc.queryForObject(
            "select text from assignment_submissions where assignment_id=?", String.class, id));
    assertThrows(ResponseStatusException.class, () -> assignments.submissions(outsider, id));
    jdbc.update("update assignments set due_at=now()-interval '1 hour' where id=?", id);
    assertThrows(
        ResponseStatusException.class,
        () -> assignments.submit(student, id, new AssignmentController.Submission("Late")));
  }
}
