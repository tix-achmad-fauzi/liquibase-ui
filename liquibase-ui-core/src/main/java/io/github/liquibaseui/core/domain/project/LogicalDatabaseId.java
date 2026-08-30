package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.UUID;

public record LogicalDatabaseId(UUID value) {

  public LogicalDatabaseId {
    Objects.requireNonNull(value, "logical database id is required");
  }

  public static LogicalDatabaseId random() {
    return new LogicalDatabaseId(UUID.randomUUID());
  }
}
