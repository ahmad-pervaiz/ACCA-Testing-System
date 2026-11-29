package com.examledger.notifications;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
  private final JdbcTemplate jdbc;

  public NotificationController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping
  Object list(Authentication auth) {
    return jdbc.queryForList(
        "select id,title,body,read_at,created_at from notifications where user_id=? order by"
            + " created_at desc limit 100",
        UUID.fromString(auth.getName()));
  }

  @PostMapping("/{id}/read")
  void markRead(Authentication auth, @PathVariable UUID id) {
    if (jdbc.update(
            "update notifications set read_at=coalesce(read_at,now()) where id=? and user_id=?",
            id,
            UUID.fromString(auth.getName()))
        != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  }
}
