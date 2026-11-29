package com.examledger.examinations;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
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
class ExaminationIntegrationTest {
  @Autowired ExaminationService exams;
  @Autowired JdbcTemplate jdbc;
  @Autowired ObjectMapper json;
  @Autowired com.examledger.notifications.LearningReminderWorker reminders;
  @Autowired com.examledger.analytics.AnalyticsController analytics;

  record Fixture(
      Authentication teacher, Authentication student, UUID classroom, UUID exam, UUID version) {}

  private Authentication user(String role) {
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

  private Fixture fixture() throws Exception {
    var teacher = user("TEACHER");
    var student = user("STUDENT");
    UUID classroom = UUID.randomUUID(),
        subject = UUID.randomUUID(),
        qualification = UUID.randomUUID();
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
        UUID.fromString(teacher.getName()),
        subject,
        "Fixture",
        "Batch");
    jdbc.update(
        "insert into enrollments(classroom_id,student_id,status) values (?,?,'APPROVED')",
        classroom,
        UUID.fromString(student.getName()));
    var input =
        json.readTree(
            """
            {"mock_name":"Fixture exam","time_limit_minutes":10,"questions":[{"question_number":1,"question_text":"Asset?","option_a":"Land","option_b":"Inventory","correct_option":"B","marks":2,"explanation":"Secret explanation"}]}
            """);
    var ids =
        exams.create(
            teacher,
            new ExaminationService.ImportRequest(
                classroom, input, null, 1, "EXAMINATION", null, null, null, null));
    exams.publish(teacher, ids.get("id"));
    return new Fixture(teacher, student, classroom, ids.get("id"), ids.get("versionId"));
  }

  @Test
  void remindersAndWeeklyReportsAreDeduplicated() throws Exception {
    var f = fixture();
    jdbc.update(
        "update examination_versions set opens_at=now()+interval '1 hour' where id=?", f.version());
    reminders.examinationReminders();
    reminders.examinationReminders();
    assertEquals(
        1,
        jdbc.queryForObject(
            "select count(*) from notifications where user_id=? and title='Upcoming examination'",
            Integer.class,
            UUID.fromString(f.student().getName())));
    jdbc.update("update examination_versions set opens_at=null where id=?", f.version());
    var attempt = exams.begin(f.student(), f.version());
    exams.submit(f.student(), attempt.id());
    reminders.weeklyReports();
    reminders.weeklyReports();
    assertEquals(
        1,
        jdbc.queryForObject(
            "select count(*) from notifications where user_id=? and title='Your weekly"
                + " performance'",
            Integer.class,
            UUID.fromString(f.student().getName())));
    assertFalse(((java.util.List<?>) analytics.student(f.student()).get("subjects")).isEmpty());
    assertFalse(((java.util.List<?>) analytics.teacher(f.teacher()).get("classrooms")).isEmpty());
  }

  @Test
  void gradesPersistedAnswersAndSubmissionIsIdempotent() throws Exception {
    var f = fixture();
    var attempt = exams.begin(f.student(), f.version());
    UUID q = attempt.questions().getFirst().id();
    String payload = json.writeValueAsString(attempt);
    assertFalse(payload.contains("correct_option"));
    assertFalse(payload.contains("Secret explanation"));
    exams.save(
        f.student(),
        attempt.id(),
        new ExaminationService.SaveRequest(0, 1, Map.of(q, json.readTree("\"B\"")), Set.of(q)));
    var result = exams.submit(f.student(), attempt.id());
    assertEquals(new BigDecimal("100.00"), result.get("percentage"));
    assertFalse((Boolean) result.get("explanationsReleased"));
    assertFalse(result.containsKey("review"));
    exams.submit(f.student(), attempt.id());
    assertEquals(
        1,
        jdbc.queryForObject(
            "select count(*) from results where attempt_id=?", Integer.class, attempt.id()));
    assertThrows(ResponseStatusException.class, () -> exams.begin(f.student(), f.version()));
  }

  @Test
  void revisionsPreserveStartedAttemptsAndTheirTitleAndKey() throws Exception {
    var f = fixture();
    var attempt = exams.begin(f.student(), f.version());
    var updated =
        json.readTree(
            "{\"mock_name\":\"New"
                + " version\",\"questions\":[{\"question_number\":1,\"question_text\":\"Changed"
                + " question\",\"option_a\":\"Yes\",\"option_b\":\"No\",\"correct_option\":\"A\"}]}");
    var revision =
        exams.create(
            f.teacher(),
            new ExaminationService.ImportRequest(
                f.classroom(), updated, null, 1, "EXAMINATION", null, null, null, f.exam()));
    exams.publish(f.teacher(), f.exam());
    assertNotEquals(f.version(), revision.get("versionId"));
    exams.save(
        f.student(),
        attempt.id(),
        new ExaminationService.SaveRequest(
            0, 1, Map.of(attempt.questions().getFirst().id(), json.readTree("\"B\"")), Set.of()));
    var result = exams.submit(f.student(), attempt.id());
    assertEquals(new BigDecimal("100.00"), result.get("percentage"));
    assertEquals("Fixture exam", result.get("title"));
    assertEquals(
        revision.get("versionId"), exams.list(f.student(), false).getFirst().get("version_id"));
  }

  @Test
  void resumeReturnsSameAttemptAndStaleRevisionCannotOverwrite() throws Exception {
    var f = fixture();
    var attempt = exams.begin(f.student(), f.version());
    assertEquals(attempt.id(), exams.begin(f.student(), f.version()).id());
    exams.save(
        f.student(), attempt.id(), new ExaminationService.SaveRequest(0, 1, Map.of(), Set.of()));
    assertThrows(
        ResponseStatusException.class,
        () ->
            exams.save(
                f.student(),
                attempt.id(),
                new ExaminationService.SaveRequest(0, 1, Map.of(), Set.of())));
  }

  @Test
  void otherStudentCannotReadSaveOrSubmitAttempt() throws Exception {
    var f = fixture();
    var attempt = exams.begin(f.student(), f.version());
    var outsider = user("STUDENT");
    assertThrows(ResponseStatusException.class, () -> exams.attempt(outsider, attempt.id()));
    assertThrows(ResponseStatusException.class, () -> exams.submit(outsider, attempt.id()));
    assertThrows(
        ResponseStatusException.class,
        () ->
            exams.save(
                outsider,
                attempt.id(),
                new ExaminationService.SaveRequest(0, 1, Map.of(), Set.of())));
  }

  @Test
  void timeoutRejectsLateAnswersAndWorkerGradesSavedResponses() throws Exception {
    var f = fixture();
    var attempt = exams.begin(f.student(), f.version());
    jdbc.update(
        "update attempts set started_at=now()-interval '20 minutes',deadline_at=now()-interval '10"
            + " minutes' where id=?",
        attempt.id());
    assertThrows(
        ResponseStatusException.class,
        () ->
            exams.save(
                f.student(),
                attempt.id(),
                new ExaminationService.SaveRequest(0, 1, Map.of(), Set.of())));
    exams.expireDue();
    assertEquals(new BigDecimal("0.00"), exams.result(f.student(), attempt.id()).get("percentage"));
  }

  @Test
  void pendingEnrollmentCannotBeginAndUnknownQuestionsCannotBeSaved() throws Exception {
    var f = fixture();
    var attempt = exams.begin(f.student(), f.version());
    assertThrows(
        ResponseStatusException.class,
        () ->
            exams.save(
                f.student(),
                attempt.id(),
                new ExaminationService.SaveRequest(
                    0, 1, Map.of(UUID.randomUUID(), json.readTree("\"B\"")), Set.of())));
    jdbc.update("update enrollments set status='PENDING' where classroom_id=?", f.classroom());
    assertThrows(ResponseStatusException.class, () -> exams.begin(f.student(), f.version()));
  }
}
