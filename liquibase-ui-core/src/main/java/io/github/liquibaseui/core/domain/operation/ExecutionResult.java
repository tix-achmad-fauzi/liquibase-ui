package io.github.liquibaseui.core.domain.operation;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record ExecutionResult(
    OperationId operationId,
    boolean success,
    String message,
    Instant completedAt
) {

  public ExecutionResult {
    Objects.requireNonNull(operationId, "operation id is required");
    Objects.requireNonNull(message, "message is required");
    Objects.requireNonNull(completedAt, "completedAt is required");
  }

  public Optional<String> failureMessage() {
    return success ? Optional.empty() : Optional.of(message);
  }
}
