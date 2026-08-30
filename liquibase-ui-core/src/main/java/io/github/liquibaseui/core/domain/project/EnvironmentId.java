package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.UUID;

public record EnvironmentId(UUID value) {

  public EnvironmentId {
    Objects.requireNonNull(value, "environment id is required");
  }

  public static EnvironmentId random() {
    return new EnvironmentId(UUID.randomUUID());
  }
}
