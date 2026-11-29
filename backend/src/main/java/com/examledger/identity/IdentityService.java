package com.examledger.identity;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IdentityService {
  private final AccountRepository accounts;
  private final PasswordEncoder encoder;
  private final JdbcTemplate jdbc;

  public IdentityService(AccountRepository accounts, PasswordEncoder encoder, JdbcTemplate jdbc) {
    this.accounts = accounts;
    this.encoder = encoder;
    this.jdbc = jdbc;
  }

  public static String digest(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public static String randomToken() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private String hashPassword(String password) {
    if (password == null
        || password.length() < 12
        || password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Password must have at least 12 characters and at most 72 UTF-8 bytes");
    return encoder.encode(password);
  }

  @Transactional
  public void register(String email, String name, String password, String role) {
    email = email.trim().toLowerCase(Locale.ROOT);
    if (!Set.of("STUDENT", "TEACHER").contains(role))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    if (accounts.findByEmail(email).isPresent()) return;
    Account account =
        accounts.saveAndFlush(new Account(email, name.trim(), hashPassword(password), role));
    if (role.equals("TEACHER"))
      jdbc.update("insert into teacher_profiles(user_id) values (?)", account.id);
    else jdbc.update("insert into student_profiles(user_id) values (?)", account.id);
    issue(account, "VERIFY_EMAIL");
  }

  @Transactional
  public void requestReset(String email) {
    accounts
        .findByEmail(email.trim().toLowerCase(Locale.ROOT))
        .filter(a -> !a.status.equals("SUSPENDED"))
        .ifPresent(a -> issue(a, "RESET_PASSWORD"));
  }

  private void issue(Account account, String purpose) {
    String raw = randomToken();
    UUID tokenId = UUID.randomUUID();
    jdbc.update(
        "insert into account_tokens(id,user_id,token_hash,purpose,expires_at) values (?,?,?,?,now()"
            + " + interval '30 minutes')",
        tokenId,
        account.id,
        digest(raw),
        purpose);
    // The private mail job is durable; the raw token is never returned by the API.
    jdbc.update(
        "insert into background_jobs(id,kind,deduplication_key,payload) values"
            + " (?,'ACCOUNT_EMAIL',?,jsonb_build_object('email',cast(? as text),'purpose',cast(? as"
            + " text),'token',cast(? as text)))",
        UUID.randomUUID(),
        "account-token:" + tokenId,
        account.email,
        purpose,
        raw);
  }

  @Transactional
  public void consume(String token, String purpose, String newPassword) {
    var rows =
        jdbc.queryForList(
            "select id,user_id from account_tokens where token_hash=? and purpose=? and consumed_at"
                + " is null and expires_at>now() for update",
            digest(token),
            purpose);
    if (rows.isEmpty())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired token");
    var row = rows.getFirst();
    Account account = accounts.findById((UUID) row.get("user_id")).orElseThrow();
    if (account.status.equals("SUSPENDED"))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired token");
    if (purpose.equals("RESET_PASSWORD")) {
      account.passwordHash = hashPassword(newPassword);
      jdbc.update("delete from spring_session where principal_name=?", account.id.toString());
      jdbc.update(
          "update account_tokens set consumed_at=now() where user_id=? and purpose='RESET_PASSWORD'"
              + " and consumed_at is null",
          account.id);
    }
    account.emailVerifiedAt = Instant.now();
    account.updatedAt = Instant.now();
    account.status = "ACTIVE";
    jdbc.update("update account_tokens set consumed_at=now() where id=?", row.get("id"));
  }
}
