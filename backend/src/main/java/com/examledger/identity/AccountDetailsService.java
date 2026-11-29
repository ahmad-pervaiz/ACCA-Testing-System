package com.examledger.identity;

import java.util.Locale;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
public class AccountDetailsService implements UserDetailsService {
  private final AccountRepository accounts;

  public AccountDetailsService(AccountRepository accounts) {
    this.accounts = accounts;
  }

  @Override
  public UserDetails loadUserByUsername(String email) {
    Account account =
        accounts
            .findByEmail(email.trim().toLowerCase(Locale.ROOT))
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    return User.withUsername(account.id.toString())
        .password(account.passwordHash == null ? "" : account.passwordHash)
        .roles(account.roles.toArray(String[]::new))
        .disabled(!"ACTIVE".equals(account.status) || account.emailVerifiedAt == null)
        .build();
  }
}
