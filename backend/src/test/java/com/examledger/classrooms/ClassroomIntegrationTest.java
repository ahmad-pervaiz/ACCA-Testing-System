package com.examledger.classrooms;

import static org.junit.jupiter.api.Assertions.*;

import com.examledger.identity.IdentityService;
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
class ClassroomIntegrationTest {
  @Autowired ClassroomController controller;
  @Autowired JdbcTemplate jdbc;

  private Authentication account(String role, boolean approved) {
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
          "insert into teacher_profiles(user_id,verification_status) values (?,?)",
          id,
          approved ? "APPROVED" : "PENDING");
    else jdbc.update("insert into student_profiles(user_id) values (?)", id);
    return new UsernamePasswordAuthenticationToken(id.toString(), "", List.of());
  }

  private UUID classroom(Authentication teacher, boolean auto) {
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
    return controller
        .create(teacher, new ClassroomController.NewClassroom(subject, "Class", "Batch", auto))
        .get("id");
  }

  @Test
  void unverifiedTeacherCannotCreateClassroom() {
    Authentication teacher = account("TEACHER", false);
    assertThrows(ResponseStatusException.class, () -> classroom(teacher, false));
  }

  @Test
  void invitationDefaultsToPendingAndTeacherCanApprove() {
    Authentication teacher = account("TEACHER", true), student = account("STUDENT", false);
    UUID classroom = classroom(teacher, false);
    String code = controller.invitation(teacher, classroom).get("code");
    assertEquals(
        "PENDING", controller.join(student, new ClassroomController.Join(code)).get("status"));
    assertEquals(
        "PENDING", controller.join(student, new ClassroomController.Join(code)).get("status"));
    controller.decide(
        teacher,
        classroom,
        UUID.fromString(student.getName()),
        new ClassroomController.Decision("APPROVED"));
    assertEquals(
        "APPROVED", controller.join(student, new ClassroomController.Join(code)).get("status"));
  }

  @Test
  void otherTeacherCannotInspectEnrollmentsOrRotateCode() {
    Authentication owner = account("TEACHER", true), outsider = account("TEACHER", true);
    UUID classroom = classroom(owner, false);
    assertThrows(ResponseStatusException.class, () -> controller.enrollments(outsider, classroom));
    assertThrows(ResponseStatusException.class, () -> controller.invitation(outsider, classroom));
  }

  @Test
  void rotatedInvitationIsInvalidAndAutoEnrollmentIsExplicit() {
    Authentication owner = account("TEACHER", true), student = account("STUDENT", false);
    UUID classroom = classroom(owner, true);
    String old = controller.invitation(owner, classroom).get("code");
    String current = controller.invitation(owner, classroom).get("code");
    assertThrows(
        ResponseStatusException.class,
        () -> controller.join(student, new ClassroomController.Join(old)));
    assertEquals(
        "APPROVED", controller.join(student, new ClassroomController.Join(current)).get("status"));
    assertNotEquals(current, IdentityService.digest(current));
  }
}
