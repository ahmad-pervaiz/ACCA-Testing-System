package com.examledger.identity;

import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.*;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
  private final IdentityService identity;
  private final AuthenticationManager authenticationManager;
  private final AccountRepository accounts;

  public AuthController(
      IdentityService identity,
      AuthenticationManager authenticationManager,
      AccountRepository accounts) {
    this.identity = identity;
    this.authenticationManager = authenticationManager;
    this.accounts = accounts;
  }

  public record Registration(
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(max = 160) String fullName,
      @NotBlank @Size(min = 12, max = 72) String password,
      @NotBlank @Pattern(regexp = "STUDENT|TEACHER") String role) {}

  public record Login(@NotBlank @Email String email, @NotBlank @Size(max = 72) String password) {}

  public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {}

  public record TokenRequest(@NotBlank @Size(max = 128) String token) {}

  public record ResetRequest(
      @NotBlank @Size(max = 128) String token,
      @NotBlank @Size(min = 12, max = 72) String password) {}

  public record AccountView(UUID id, String email, String fullName, Set<String> roles) {}

  @GetMapping("/csrf")
  Map<String, String> csrf(CsrfToken token) {
    return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
  }

  @PostMapping("/register")
  Map<String, String> register(@Valid @RequestBody Registration input) {
    identity.register(input.email(), input.fullName(), input.password(), input.role());
    return Map.of(
        "message", "If registration is available, check your email to verify your account.");
  }

  @PostMapping("/login")
  AccountView login(
      @Valid @RequestBody Login input, HttpServletRequest request, HttpServletResponse response) {
    Authentication auth =
        authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(input.email(), input.password()));
    if (request.getSession(false) != null) request.changeSessionId();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(auth);
    SecurityContextHolder.setContext(context);
    new HttpSessionSecurityContextRepository().saveContext(context, request, response);
    new HttpSessionCsrfTokenRepository().saveToken(null, request, response);
    return view(auth);
  }

  @GetMapping("/me")
  AccountView me(Authentication auth) {
    return view(auth);
  }

  private AccountView view(Authentication auth) {
    Account a = accounts.findById(UUID.fromString(auth.getName())).orElseThrow();
    return new AccountView(a.id, a.email, a.fullName, Set.copyOf(a.roles));
  }

  @PostMapping("/verify-email")
  Map<String, String> verify(@Valid @RequestBody TokenRequest input) {
    identity.consume(input.token(), "VERIFY_EMAIL", null);
    return Map.of("message", "Email verified. You can sign in.");
  }

  @PostMapping("/forgot-password")
  Map<String, String> forgot(@Valid @RequestBody EmailRequest input) {
    identity.requestReset(input.email());
    return Map.of("message", "If your account is eligible, a reset email will be sent.");
  }

  @PostMapping("/reset-password")
  Map<String, String> reset(@Valid @RequestBody ResetRequest input) {
    identity.consume(input.token(), "RESET_PASSWORD", input.password());
    return Map.of("message", "Password updated. Please sign in.");
  }
}
