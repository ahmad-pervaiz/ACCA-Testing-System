package com.examledger.analytics;

import com.examledger.identity.AccessPolicy;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
  private final JdbcTemplate jdbc;
  private final AccessPolicy access;

  public AnalyticsController(JdbcTemplate jdbc, AccessPolicy access) {
    this.jdbc = jdbc;
    this.access = access;
  }

  @GetMapping("/student")
  public Map<String, Object> student(Authentication auth) {
    UUID id = access.require(auth, "STUDENT");
    var subjects =
        jdbc.queryForList(
            "select s.name as subject,count(*) as attempts,round(avg(r.percentage),2) as"
                + " average,round(100.0*count(*) filter(where r.passed)/nullif(count(*),0),2) as"
                + " pass_rate from results r join attempts a on a.id=r.attempt_id join"
                + " examination_versions v on v.id=a.examination_version_id join examinations e on"
                + " e.id=v.examination_id join classrooms c on c.id=e.classroom_id join subjects s"
                + " on s.id=c.subject_id where a.student_id=? group by s.id,s.name order by s.name",
            id);
    var trends =
        jdbc.queryForList(
            "select v.title,r.percentage,a.submitted_at,r.percentage-lag(r.percentage)"
                + " over(partition by c.subject_id order by a.submitted_at) as change_from_previous"
                + " from results r join attempts a on a.id=r.attempt_id join examination_versions v"
                + " on v.id=a.examination_version_id join examinations e on e.id=v.examination_id"
                + " join classrooms c on c.id=e.classroom_id where a.student_id=? order by"
                + " a.submitted_at desc",
            id);
    var topics =
        jdbc.queryForList(
            "select coalesce(t.name,'Unmapped questions') as topic,round(100.0*count(*)"
                + " filter(where i.correct)/nullif(count(*),0),2) as accuracy,count(*) as questions"
                + " from result_items i join attempts a on a.id=i.attempt_id join question_versions"
                + " qv on qv.id=i.question_version_id join questions q on q.id=qv.question_id left"
                + " join topics t on t.id=q.topic_id where a.student_id=? group by t.id,t.name"
                + " order by accuracy",
            id);
    List<String> recommendations = new ArrayList<>();
    for (var topic : topics)
      if (((Number) topic.get("accuracy")).doubleValue() < 60)
        recommendations.add(
            "Review " + topic.get("topic") + " and complete another practice attempt.");
    return Map.of(
        "subjects",
        subjects,
        "trends",
        trends,
        "topics",
        topics,
        "recommendations",
        recommendations);
  }

  @GetMapping("/teacher")
  public Map<String, Object> teacher(Authentication auth) {
    UUID id = access.teacher(auth);
    var classrooms =
        jdbc.queryForList(
            "select c.id,c.name,count(r.attempt_id) as submissions,round(avg(r.percentage),2) as"
                + " average,round(100.0*count(*) filter(where"
                + " r.passed)/nullif(count(r.attempt_id),0),2) as pass_rate from classrooms c left"
                + " join examinations e on e.classroom_id=c.id left join examination_versions v on"
                + " v.examination_id=e.id left join attempts a on a.examination_version_id=v.id"
                + " left join results r on r.attempt_id=a.id where c.teacher_id=? group by"
                + " c.id,c.name order by c.name",
            id);
    var questions =
        jdbc.queryForList(
            "select qv.id,qv.prompt,count(*) as responses,round(100.0*count(*) filter(where"
                + " i.correct)/count(*),2) as accuracy from result_items i join question_versions"
                + " qv on qv.id=i.question_version_id where qv.teacher_id=? group by"
                + " qv.id,qv.prompt order by accuracy",
            id);
    var pending =
        jdbc.queryForList(
            "select v.title,u.full_name,v.closes_at,case when v.closes_at<now() then 'MISSED' else"
                + " 'PENDING' end as status from examinations e join examination_versions v on"
                + " v.examination_id=e.id join enrollments en on en.classroom_id=e.classroom_id and"
                + " en.status='APPROVED' join users u on u.id=en.student_id where e.teacher_id=?"
                + " and e.status='PUBLISHED' and not exists(select 1 from attempts a where"
                + " a.examination_version_id=v.id and a.student_id=en.student_id and"
                + " a.status='SUBMITTED') order by v.closes_at nulls last",
            id);
    return Map.of("classrooms", classrooms, "questions", questions, "pending", pending);
  }

  @GetMapping(value = "/teacher/results.csv", produces = "text/csv")
  public ResponseEntity<String> csv(Authentication auth) {
    UUID id = access.teacher(auth);
    var rows =
        jdbc.queryForList(
            "select"
                + " v.title,u.full_name,r.marks_obtained,r.total_marks,r.percentage,r.passed,a.submitted_at"
                + " from results r join attempts a on a.id=r.attempt_id join users u on"
                + " u.id=a.student_id join examination_versions v on v.id=a.examination_version_id"
                + " join examinations e on e.id=v.examination_id where e.teacher_id=? order by"
                + " a.submitted_at desc",
            id);
    StringBuilder out =
        new StringBuilder("Examination,Student,Marks,Total,Percentage,Passed,Submitted at\r\n");
    for (var row : rows) {
      boolean first = true;
      for (Object value : row.values()) {
        if (!first) out.append(',');
        first = false;
        out.append(csvCell(value));
      }
      out.append("\r\n");
    }
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=examledger-results.csv")
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(out.toString());
  }

  @GetMapping("/teacher/results.xlsx")
  public ResponseEntity<byte[]> excel(Authentication auth) throws java.io.IOException {
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=examledger-results.xlsx")
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .body(ReportRenderer.excel(reportRows(auth)));
  }

  @GetMapping("/teacher/results.pdf")
  public ResponseEntity<byte[]> pdf(Authentication auth) throws java.io.IOException {
    try {
      return ResponseEntity.ok()
          .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=examledger-results.pdf")
          .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
          .contentType(MediaType.APPLICATION_PDF)
          .body(ReportRenderer.pdf(reportRows(auth)));
    } catch (IllegalArgumentException error) {
      throw new org.springframework.web.server.ResponseStatusException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "This PDF font cannot represent a character in the report. Use the Excel export to"
              + " preserve all text.");
    }
  }

  private List<Map<String, Object>> reportRows(Authentication auth) {
    return jdbc.queryForList(
        "select"
            + " v.title,u.full_name,r.marks_obtained,r.total_marks,r.percentage,r.passed,a.submitted_at"
            + " from results r join attempts a on a.id=r.attempt_id join users u on"
            + " u.id=a.student_id join examination_versions v on v.id=a.examination_version_id join"
            + " examinations e on e.id=v.examination_id where e.teacher_id=? order by"
            + " a.submitted_at desc",
        access.teacher(auth));
  }

  static String csvCell(Object value) {
    String text = value == null ? "" : value.toString();
    if (!text.stripLeading().isEmpty() && "=+@-".indexOf(text.stripLeading().charAt(0)) >= 0)
      text = "'" + text;
    return "\"" + text.replace("\"", "\"\"") + "\"";
  }
}
