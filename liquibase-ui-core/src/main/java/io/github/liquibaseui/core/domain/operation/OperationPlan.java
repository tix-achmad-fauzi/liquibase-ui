package io.github.liquibaseui.core.domain.operation;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import java.util.Objects;

public record OperationPlan(
    OperationId id,
    ConnectionId connectionId,
    OperationType type,
    String previewSql,
    Instant createdAt
) {

  public OperationPlan {
    Objects.requireNonNull(id, "operation id is required");
    Objects.requireNonNull(connectionId, "connection id is required");
    Objects.requireNonNull(type, "operation type is required");
    previewSql = normalizedSql(previewSql);
    Objects.requireNonNull(createdAt, "createdAt is required");
  }

  private static String normalizedSql(String value) {
    Objects.requireNonNull(value, "preview SQL is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException("preview SQL must not be empty");
    }
    return normalized;
  }
}
