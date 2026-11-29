package com.examledger.identity;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "EXAMLEDGER_DB_TESTS", matches = "true")
class IdentityIntegrationTest {
  @Autowired IdentityService identity;
  @Autowired AccountRepository accounts;
  @Autowired JdbcTemplate jdbc;
  @Autowired PasswordEncoder passwords;
  @Autowired MockMvc mvc;

  private String email() {
    return UUID.randomUUID() + "@example.test";
  }

  private String token(UUID id, String purpose) {
    String token = IdentityService.randomToken();
    jdbc.update(
        "insert into account_tokens(id,user_id,token_hash,purpose,expires_at) values"
            + " (?,?,?,?,now()+interval '10 minutes')",
        UUID.randomUUID(),
        id,
        IdentityService.digest(token),
        purpose);
    return token;
  }

  @Test
  void registrationHashesPasswordAndRequiresVerification() {
    String email = email();
    identity.register(email, "Test Student", "long-test-password", "STUDENT");
    Account account = accounts.findByEmail(email).orElseThrow();
    assertTrue(passwords.matches("long-test-password", account.passwordHash));
    assertEquals("PENDING_VERIFICATION", account.status);
    assertNull(account.emailVerifiedAt);
    assertEquals(
        1,
        jdbc.queryForObject(
            "select count(*) from student_profiles where user_id=?", Integer.class, account.id));
  }

  @Test
  void registrationCannotCreateAnAdministrator() {
    assertThrows(
        ResponseStatusException.class,
        () -> identity.register(email(), "Admin", "long-test-password", "ADMIN"));
  }

  @Test
  void verificationIsSingleUse() {
    String email = email();
    identity.register(email, "Test Student", "long-test-password", "STUDENT");
    Account account = accounts.findByEmail(email).orElseThrow();
    String raw = token(account.id, "VERIFY_EMAIL");
    identity.consume(raw, "VERIFY_EMAIL", null);
    assertEquals("ACTIVE", account.status);
    assertThrows(ResponseStatusException.class, () -> identity.consume(raw, "VERIFY_EMAIL", null));
  }

  @Test
  void expiredTokenIsRejected() {
    String email = email();
    identity.register(email, "Test Student", "long-test-password", "STUDENT");
    String raw = token(accounts.findByEmail(email).orElseThrow().id, "VERIFY_EMAIL");
    jdbc.update(
        "update account_tokens set expires_at=now()-interval '1 minute' where token_hash=?",
        IdentityService.digest(raw));
    assertThrows(ResponseStatusException.class, () -> identity.consume(raw, "VERIFY_EMAIL", null));
  }

  @Test
  void resetChangesPasswordAndConsumesAllResetTokens() {
    String email = email();
    identity.register(email, "Test Student", "long-test-password", "STUDENT");
    Account account = accounts.findByEmail(email).orElseThrow();
    String raw = token(account.id, "RESET_PASSWORD"), other = token(account.id, "RESET_PASSWORD");
    identity.consume(raw, "RESET_PASSWORD", "replacement-password");
    assertTrue(passwords.matches("replacement-password", account.passwordHash));
    assertThrows(
        ResponseStatusException.class,
        () -> identity.consume(other, "RESET_PASSWORD", "another-password"));
  }

  @Test
  void authPostWithoutCsrfIsDenied() throws Exception {
    mvc.perform(
            post("/api/auth/login")
                .contentType("application/json")
                .content("{\"email\":\"nobody@example.test\",\"password\":\"long-test-password\"}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void unverifiedLoginIsDenied() throws Exception {
    String email = email();
    identity.register(email, "Test Student", "long-test-password", "STUDENT");
    mvc.perform(
            post("/api/auth/login")
                .with(csrf())
                .contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"long-test-password\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void verifiedLoginReturnsProfileWithoutPassword() throws Exception {
    String email = email();
    identity.register(email, "Test Student", "long-test-password", "STUDENT");
    Account account = accounts.findByEmail(email).orElseThrow();
    identity.consume(token(account.id, "VERIFY_EMAIL"), "VERIFY_EMAIL", null);
    mvc.perform(
            post("/api/auth/login")
                .with(csrf())
                .contentType("application/json")
                .content("{\"email\":\"" + email + "\",\"password\":\"long-test-password\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("email").value(email))
        .andExpect(jsonPath("passwordHash").doesNotExist());
  }
}
