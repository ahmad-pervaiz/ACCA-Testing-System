package com.examledger.identity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "users")
public class Account {
  @Id UUID id;

  @Column(nullable = false)
  String email;

  @Column(name = "password_hash")
  String passwordHash;

  @Column(name = "full_name", nullable = false)
  String fullName;

  @Column(name = "email_verified_at")
  Instant emailVerifiedAt;

  @Column(nullable = false)
  String status;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  Instant updatedAt;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
  @Column(name = "role")
  Set<String> roles = new HashSet<>();

  protected Account() {}

  Account(String email, String fullName, String hash, String role) {
    id = UUID.randomUUID();
    this.email = email;
    this.fullName = fullName;
    passwordHash = hash;
    status = "PENDING_VERIFICATION";
    createdAt = updatedAt = Instant.now();
    roles.add(role);
  }

  public UUID getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getFullName() {
    return fullName;
  }

  public Set<String> getRoles() {
    return Set.copyOf(roles);
  }
}
