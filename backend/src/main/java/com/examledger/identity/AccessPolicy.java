package com.examledger.identity;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccessPolicy {
  private final JdbcTemplate jdbc;

  public AccessPolicy(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public UUID require(Authentication auth, String role) {
    if (auth == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    UUID id;
    try {
      id = UUID.fromString(auth.getName());
    } catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    Integer count =
        jdbc.queryForObject(
            "select count(*) from users u join user_roles r on r.user_id=u.id where u.id=? and"
                + " r.role=? and u.status='ACTIVE' and u.email_verified_at is not null",
            Integer.class,
            id,
            role);
    if (count == null || count == 0) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    return id;
  }

  public UUID teacher(Authentication auth) {
    UUID id = require(auth, "TEACHER");
    if (!Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from teacher_profiles where user_id=? and"
                + " verification_status='APPROVED')",
            Boolean.class,
            id)))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Teacher verification is required");
    return id;
  }

  public void ownClassroom(UUID classroom, UUID teacher) {
    if (!Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from classrooms where id=? and teacher_id=? and not archived)",
            Boolean.class,
            classroom,
            teacher))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  }
}
