package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.UUID;

public record CredentialId(UUID value) {

  public CredentialId {
    Objects.requireNonNull(value, "credential id is required");
  }

  public static CredentialId random() {
    return new CredentialId(UUID.randomUUID());
  }
}
