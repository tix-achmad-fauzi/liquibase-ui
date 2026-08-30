package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;

public interface MigrationEngine {

  String preview(OperationPlan plan);

  ExecutionResult execute(OperationPlan plan);

  default ExecutionResult execute(OperationPlan plan, String observedFingerprint) {
    return execute(plan);
  }
}
