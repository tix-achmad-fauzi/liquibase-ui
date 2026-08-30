package io.github.liquibaseui.core.domain.operation;

import java.util.Objects;
import java.util.UUID;

public record OperationId(UUID value) {

  public OperationId {
    Objects.requireNonNull(value, "operation id is required");
  }

  public static OperationId random() {
    return new OperationId(UUID.randomUUID());
  }
}
