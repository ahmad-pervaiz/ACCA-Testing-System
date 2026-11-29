package com.examledger.classrooms;

import com.examledger.identity.*;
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
public class ClassroomController {
  private final JdbcTemplate jdbc;
  private final AccessPolicy access;

  public ClassroomController(JdbcTemplate jdbc, AccessPolicy access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  public record NewClassroom(
      @NotNull UUID subjectId,
      @NotBlank @Size(max = 160) String name,
      @NotBlank @Size(max = 160) String batch,
      boolean autoEnroll) {}

  public record Join(@NotBlank @Size(max = 128) String code) {}

  public record Decision(@NotBlank @Pattern(regexp = "APPROVED|REJECTED") String status) {}

  public record TeacherDecision(
      @NotBlank @Pattern(regexp = "APPROVED|REJECTED") String status,
      @NotBlank @Size(max = 2000) String reason) {}

  public record Subject(
      @NotBlank @Size(max = 160) String qualification,
      @NotBlank @Size(max = 32) String code,
      @NotBlank @Size(max = 160) String name) {}

  @GetMapping("/catalog/subjects")
  public List<Map<String, Object>> subjects() {
    return jdbc.queryForList(
        "select s.id,s.code,s.name,q.name as qualification from subjects s join qualifications q on"
            + " q.id=s.qualification_id order by q.name,s.code");
  }

  @PostMapping("/catalog/subjects")
  @Transactional
  public Map<String, UUID> subject(Authentication auth, @Valid @RequestBody Subject input) {
    access.require(auth, "ADMIN");
    UUID qualification = UUID.randomUUID();
    jdbc.update(
        "insert into qualifications(id,name) values (?,?) on conflict(name) do nothing",
        qualification,
        input.qualification());
    qualification =
        jdbc.queryForObject(
            "select id from qualifications where name=?", UUID.class, input.qualification());
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into subjects(id,qualification_id,code,name) values (?,?,?,?)",
        id,
        qualification,
        input.code(),
        input.name());
    return Map.of("id", id);
  }

  @GetMapping("/teachers")
  public List<Map<String, Object>> discover(@RequestParam(required = false) UUID subjectId) {
    return jdbc.queryForList(
        "select u.id,u.full_name,t.biography from users u join teacher_profiles t on t.user_id=u.id"
            + " where u.status='ACTIVE' and t.verification_status='APPROVED' and (cast(? as uuid)"
            + " is null or exists(select 1 from teacher_subjects ts where ts.teacher_id=u.id and"
            + " ts.subject_id=?)) order by u.full_name limit 100",
        subjectId,
        subjectId);
  }

  @GetMapping("/admin/teachers")
  public List<Map<String, Object>> pending(Authentication auth) {
    access.require(auth, "ADMIN");
    return jdbc.queryForList(
        "select u.id,u.full_name,u.email,t.verification_status from users u join teacher_profiles t"
            + " on t.user_id=u.id where u.email_verified_at is not null order by u.created_at");
  }

  @PostMapping("/admin/teachers/{id}/verification")
  @Transactional
  public void verify(
      Authentication auth, @PathVariable UUID id, @Valid @RequestBody TeacherDecision input) {
    UUID admin = access.require(auth, "ADMIN");
    if (jdbc.update(
            "update teacher_profiles set verification_status=? where user_id=?", input.status(), id)
        != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    jdbc.update(
        "insert into teacher_verifications(id,teacher_id,reviewer_id,decision,reason) values"
            + " (?,?,?,?,?)",
        UUID.randomUUID(),
        id,
        admin,
        input.status(),
        input.reason());
    audit(admin, "TEACHER_VERIFIED", "teacher", id);
    notify(
        id,
        "Teacher verification",
        "Your verification status is " + input.status().toLowerCase(Locale.ROOT) + ".");
  }

  @PostMapping("/classrooms")
  @Transactional
  public Map<String, UUID> create(Authentication auth, @Valid @RequestBody NewClassroom input) {
    UUID teacher = access.teacher(auth), id = UUID.randomUUID();
    jdbc.update(
        "insert into classrooms(id,teacher_id,subject_id,name,batch,auto_enroll) values"
            + " (?,?,?,?,?,?)",
        id,
        teacher,
        input.subjectId(),
        input.name(),
        input.batch(),
        input.autoEnroll());
    jdbc.update(
        "insert into teacher_subjects(teacher_id,subject_id) values (?,?) on conflict do nothing",
        teacher,
        input.subjectId());
    audit(teacher, "CLASSROOM_CREATED", "classroom", id);
    return Map.of("id", id);
  }

  @GetMapping("/teacher/classrooms")
  public List<Map<String, Object>> teacherClasses(Authentication auth) {
    return jdbc.queryForList(
        "select c.*,s.name as subject from classrooms c join subjects s on s.id=c.subject_id where"
            + " c.teacher_id=? order by c.created_at desc",
        access.teacher(auth));
  }

  @GetMapping("/student/classrooms")
  public List<Map<String, Object>> studentClasses(Authentication auth) {
    return jdbc.queryForList(
        "select c.id,c.name,c.batch,s.name as subject,u.full_name as teacher,e.status from"
            + " enrollments e join classrooms c on c.id=e.classroom_id join subjects s on"
            + " s.id=c.subject_id join users u on u.id=c.teacher_id where e.student_id=? order by"
            + " e.requested_at desc",
        access.require(auth, "STUDENT"));
  }

  @PostMapping("/classrooms/{id}/invitation")
  @Transactional
  public Map<String, String> invitation(Authentication auth, @PathVariable UUID id) {
    UUID teacher = access.teacher(auth);
    access.ownClassroom(id, teacher);
    String raw = IdentityService.randomToken();
    jdbc.update(
        "update classroom_invitation_codes set revoked_at=now() where classroom_id=? and revoked_at"
            + " is null",
        id);
    jdbc.update(
        "insert into classroom_invitation_codes(id,classroom_id,code_hash,expires_at) values"
            + " (?,?,?,now()+interval '7 days')",
        UUID.randomUUID(),
        id,
        IdentityService.digest(raw));
    audit(teacher, "INVITATION_ROTATED", "classroom", id);
    return Map.of("code", raw, "expiresIn", "7 days");
  }

  @PostMapping("/enrollments")
  @Transactional
  public Map<String, String> join(Authentication auth, @Valid @RequestBody Join input) {
    UUID student = access.require(auth, "STUDENT");
    var rows =
        jdbc.queryForList(
            "select c.id,c.teacher_id,c.auto_enroll from classroom_invitation_codes i join"
                + " classrooms c on c.id=i.classroom_id where i.code_hash=? and i.revoked_at is"
                + " null and i.expires_at>now() and not c.archived for update of c",
            IdentityService.digest(input.code().trim()));
    if (rows.isEmpty())
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Invalid or expired invitation code");
    var classroom = rows.getFirst();
    UUID id = (UUID) classroom.get("id");
    String status = Boolean.TRUE.equals(classroom.get("auto_enroll")) ? "APPROVED" : "PENDING";
    int inserted =
        jdbc.update(
            "insert into enrollments(classroom_id,student_id,status) values (?,?,?) on conflict do"
                + " nothing",
            id,
            student,
            status);
    if (inserted > 0) {
      notify(
          (UUID) classroom.get("teacher_id"),
          "Enrollment request",
          "A student requested classroom enrollment.");
      audit(student, "ENROLLMENT_REQUESTED", "classroom", id);
    }
    return Map.of(
        "status",
        jdbc.queryForObject(
            "select status from enrollments where classroom_id=? and student_id=?",
            String.class,
            id,
            student));
  }

  @GetMapping("/classrooms/{id}/enrollments")
  public List<Map<String, Object>> enrollments(Authentication auth, @PathVariable UUID id) {
    access.ownClassroom(id, access.teacher(auth));
    return jdbc.queryForList(
        "select e.student_id,e.status,e.requested_at,u.full_name,u.email from enrollments e join"
            + " users u on u.id=e.student_id where e.classroom_id=? order by e.requested_at",
        id);
  }

  @PostMapping("/classrooms/{id}/enrollments/{studentId}")
  @Transactional
  public void decide(
      Authentication auth,
      @PathVariable UUID id,
      @PathVariable UUID studentId,
      @Valid @RequestBody Decision input) {
    UUID teacher = access.teacher(auth);
    access.ownClassroom(id, teacher);
    if (jdbc.update(
            "update enrollments set status=?,reviewed_at=now(),reviewed_by=? where classroom_id=?"
                + " and student_id=? and status='PENDING'",
            input.status(),
            teacher,
            id,
            studentId)
        != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "Enrollment is not pending");
    notify(
        studentId,
        "Enrollment updated",
        "Your classroom enrollment was " + input.status().toLowerCase(Locale.ROOT) + ".");
    audit(teacher, "ENROLLMENT_" + input.status(), "classroom", id);
  }

  private void notify(UUID user, String title, String body) {
    jdbc.update(
        "insert into notifications(id,user_id,title,body) values (?,?,?,?)",
        UUID.randomUUID(),
        user,
        title,
        body);
  }

  private void audit(UUID actor, String action, String type, UUID entity) {
    jdbc.update(
        "insert into audit_logs(id,actor_id,action,entity_type,entity_id) values (?,?,?,?,?)",
        UUID.randomUUID(),
        actor,
        action,
        type,
        entity);
  }
}
