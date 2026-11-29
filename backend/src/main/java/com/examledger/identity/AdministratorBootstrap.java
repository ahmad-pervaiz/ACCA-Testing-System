package com.examledger.identity;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Explicit first-run provisioning only; never exposes a public administrator-registration endpoint.
 */
@Component
@ConditionalOnProperty(name = "examledger.bootstrap-admin", havingValue = "true")
public class AdministratorBootstrap implements ApplicationRunner {
  private final AccountRepository accounts;
  private final PasswordEncoder passwords;
  private final String email, password;

  public AdministratorBootstrap(
      AccountRepository accounts,
      PasswordEncoder passwords,
      @Value("${ADMIN_EMAIL}") String email,
      @Value("${ADMIN_PASSWORD}") String password) {
    this.accounts = accounts;
    this.passwords = passwords;
    this.email = email.trim().toLowerCase(java.util.Locale.ROOT);
    this.password = password;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
        || password.length() < 12
        || password.getBytes(StandardCharsets.UTF_8).length > 72)
      throw new IllegalArgumentException(
          "Administrator bootstrap requires a valid email and a 12-character minimum password"
              + " (maximum 72 UTF-8 bytes)");
    if (accounts.findByEmail(email).isPresent())
      throw new IllegalStateException(
          "Administrator bootstrap cannot overwrite an existing account; disable bootstrap after"
              + " provisioning");
    Account admin = new Account(email, "Administrator", passwords.encode(password), "ADMIN");
    admin.status = "ACTIVE";
    admin.emailVerifiedAt = Instant.now();
    accounts.save(admin);
  }
}
