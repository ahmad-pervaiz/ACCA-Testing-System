package com.examledger.catalog;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CatalogService {
  private final JdbcTemplate jdbc;

  public CatalogService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public UUID topic(UUID subject, String chapter, String topic) {
    if (topic == null || topic.isBlank()) return null;
    topic = topic.trim();
    chapter = chapter == null || chapter.isBlank() ? "General" : chapter.trim();
    if (topic.length() > 160 || chapter.length() > 160)
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Chapter and topic names must be at most 160 characters");
    jdbc.update(
        "insert into chapters(id,subject_id,name) values (?,?,?) on conflict(subject_id,name) do"
            + " nothing",
        UUID.randomUUID(),
        subject,
        chapter);
    UUID chapterId =
        jdbc.queryForObject(
            "select id from chapters where subject_id=? and name=?", UUID.class, subject, chapter);
    jdbc.update(
        "insert into topics(id,chapter_id,name) values (?,?,?) on conflict(chapter_id,name) do"
            + " nothing",
        UUID.randomUUID(),
        chapterId,
        topic);
    return jdbc.queryForObject(
        "select id from topics where chapter_id=? and name=?", UUID.class, chapterId, topic);
  }
}
