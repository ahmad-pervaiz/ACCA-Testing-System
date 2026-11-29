package com.examledger.platform;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "EXAMLEDGER_DB_TESTS", matches = "true")
class DatabaseIntegrationTest {
  @Autowired JdbcTemplate jdbc;

  @Test
  void flywayAppliesAllMigrations() {
    assertEquals(
        4,
        jdbc.queryForObject(
            "select count(*) from flyway_schema_history where success = true", Integer.class));
    assertEquals(3, jdbc.queryForObject("select count(*) from roles", Integer.class));
  }

  @Test
  void classroomDefaultsToManualApproval() {
    UUID teacher = teacher();
    UUID classroom = classroom(teacher);
    assertEquals(
        false,
        jdbc.queryForObject(
            "select auto_enroll from classrooms where id = ?", Boolean.class, classroom));
  }

  @Test
  void databaseRejectsExaminationInAnotherTeachersClassroom() {
    UUID owner = teacher();
    UUID outsider = teacher();
    UUID classroom = classroom(owner);
    assertThrows(
        DataIntegrityViolationException.class,
        () ->
            jdbc.update(
                "insert into examinations(id,teacher_id,classroom_id,title) values (?,?,?,?)",
                UUID.randomUUID(),
                outsider,
                classroom,
                "Unauthorized"));
  }

  private UUID teacher() {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into users(id,email,full_name) values (?,?,?)",
        id,
        id + "@example.test",
        "Fixture teacher");
    jdbc.update("insert into teacher_profiles(user_id) values (?)", id);
    return id;
  }

  private UUID classroom(UUID teacher) {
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
        teacher,
        subject,
        "Class",
        "2026");
    return classroom;
  }
}
