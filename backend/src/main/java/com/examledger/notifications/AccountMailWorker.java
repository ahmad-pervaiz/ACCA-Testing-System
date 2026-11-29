package com.examledger.notifications;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "examledger.mail-enabled", havingValue = "true")
public class AccountMailWorker {
  private final JdbcTemplate jdbc;
  private final JavaMailSender sender;
  private final ObjectMapper json;
  private final String origin, from;

  public AccountMailWorker(
      JdbcTemplate jdbc,
      JavaMailSender sender,
      ObjectMapper json,
      @Value("${examledger.public-url}") String origin,
      @Value("${examledger.mail-from}") String from) {
    this.jdbc = jdbc;
    this.sender = sender;
    this.json = json;
    this.origin = origin;
    this.from = from;
  }

  @Scheduled(fixedDelay = 5000)
  @Transactional
  public void deliverOne() {
    var jobs =
        jdbc.queryForList(
            "select id,payload::text,attempts from background_jobs where kind='ACCOUNT_EMAIL' and"
                + " status='PENDING' and available_at<=now() order by available_at limit 1 for"
                + " update skip locked");
    if (jobs.isEmpty()) return;
    var job = jobs.getFirst();
    UUID id = (UUID) job.get("id");
    int tries = ((Number) job.get("attempts")).intValue() + 1;
    try {
      var payload = json.readTree((String) job.get("payload"));
      if (!Boolean.TRUE.equals(
          jdbc.queryForObject(
              "select exists(select 1 from account_tokens where token_hash=? and consumed_at is"
                  + " null and expires_at>now())",
              Boolean.class,
              com.examledger.identity.IdentityService.digest(payload.get("token").asText())))) {
        jdbc.update(
            "update background_jobs set status='FAILED',payload='{}'::jsonb,last_error='Token"
                + " expired or consumed' where id=?",
            id);
        return;
      }
      boolean verify = payload.get("purpose").asText().equals("VERIFY_EMAIL");
      SimpleMailMessage message = new SimpleMailMessage();
      message.setFrom(from);
      message.setTo(payload.get("email").asText());
      message.setSubject(
          verify ? "Verify your ExamLedger email" : "Reset your ExamLedger password");
      message.setText(
          "Open this link within 30 minutes:\n"
              + origin
              + (verify ? "/verify-email?token=" : "/reset-password?token=")
              + payload.get("token").asText());
      sender.send(message);
      jdbc.update(
          "update background_jobs set"
              + " status='COMPLETED',attempts=?,payload='{}'::jsonb,last_error=null where id=?",
          tries,
          id);
    } catch (Exception error) {
      // Do not persist SMTP exception messages: they can contain addresses or credentials.
      jdbc.update(
          "update background_jobs set status=?,attempts=?,available_at=now()+interval '1"
              + " minute',last_error='Email delivery failed' where id=?",
          tries >= 5 ? "FAILED" : "PENDING",
          tries,
          id);
    }
  }
}
