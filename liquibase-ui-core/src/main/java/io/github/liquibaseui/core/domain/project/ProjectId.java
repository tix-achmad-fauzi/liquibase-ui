package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.UUID;

public record ProjectId(UUID value) {

  public ProjectId {
    Objects.requireNonNull(value, "project id is required");
  }

  public static ProjectId random() {
    return new ProjectId(UUID.randomUUID());
  }
}
