package io.github.liquibaseui.engine.liquibase.preview;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.util.Objects;

public class PreviewMigrationEngine implements MigrationEngine {

  private final PreviewSqlGenerator previewSqlGenerator;
  private final ClockPort clockPort;

  public PreviewMigrationEngine(PreviewSqlGenerator previewSqlGenerator, ClockPort clockPort) {
    this.previewSqlGenerator = Objects.requireNonNull(previewSqlGenerator, "previewSqlGenerator is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
  }

  @Override
  public String preview(OperationPlan plan) {
    Objects.requireNonNull(plan, "plan is required");
    return previewSqlGenerator.generateUpdateSql(
        plan.connectionId(),
        plan.type(),
        plan.trackingTableName(),
        plan.lockTableName()
    );
  }

  @Override
  public ExecutionResult execute(OperationPlan plan) {
    Objects.requireNonNull(plan, "plan is required");
    return new ExecutionResult(plan.id(), true, "Execution not yet implemented", clockPort.now());
  }
}
