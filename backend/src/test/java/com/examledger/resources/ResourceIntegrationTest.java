package com.examledger.resources;

import static org.junit.jupiter.api.Assertions.*;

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
class ResourceIntegrationTest {
  @Autowired ResourceController resources;
  @Autowired JdbcTemplate jdbc;

  private Authentication teacher() {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into users(id,email,full_name,status,email_verified_at) values"
            + " (?,?,?,'ACTIVE',now())",
        id,
        id + "@example.test",
        "Teacher");
    jdbc.update("insert into user_roles(user_id,role) values (?,'TEACHER')", id);
    jdbc.update(
        "insert into teacher_profiles(user_id,verification_status) values (?,'APPROVED')", id);
    return new UsernamePasswordAuthenticationToken(id.toString(), "", List.of());
  }

  private UUID subject() {
    UUID qualification = UUID.randomUUID(), subject = UUID.randomUUID();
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
    return subject;
  }

  @Test
  void privateResourcesAreInvisibleToOtherTeachersAndAnonymousUsers() {
    var owner = teacher();
    var outsider = teacher();
    UUID id =
        resources
            .create(
                owner,
                new ResourceController.Input(
                    subject(),
                    null,
                    "Private fixture",
                    "Notes",
                    "PRIVATE",
                    "REVISION_NOTE",
                    null,
                    null,
                    null))
            .get("id");
    assertTrue(
        resources.list(owner, "Private fixture", null).stream()
            .anyMatch(row -> id.equals(row.get("id"))));
    assertFalse(
        resources.list(outsider, "Private fixture", null).stream()
            .anyMatch(row -> id.equals(row.get("id"))));
    assertFalse(
        resources.list(null, "Private fixture", null).stream()
            .anyMatch(row -> id.equals(row.get("id"))));
    assertThrows(ResponseStatusException.class, () -> resources.download(outsider, id));
  }

  @Test
  void unsafeLinksAreRejected() {
    var teacher = teacher();
    UUID subject = subject();
    assertThrows(
        ResponseStatusException.class,
        () ->
            resources.create(
                teacher,
                new ResourceController.Input(
                    subject,
                    null,
                    "Link",
                    "",
                    "PUBLIC",
                    "LINK",
                    "javascript:alert(1)",
                    null,
                    null)));
  }
}
