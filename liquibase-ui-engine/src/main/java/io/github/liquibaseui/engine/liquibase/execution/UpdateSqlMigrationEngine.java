package io.github.liquibaseui.engine.liquibase.execution;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import io.github.liquibaseui.engine.liquibase.preview.PreviewSqlGenerator;
import java.util.Objects;

public class UpdateSqlMigrationEngine implements MigrationEngine {

  private final PreviewSqlGenerator previewSqlGenerator;
  private final UpdateExecutor updateExecutor;
  private final ClockPort clockPort;

  public UpdateSqlMigrationEngine(
      PreviewSqlGenerator previewSqlGenerator,
      UpdateExecutor updateExecutor,
      ClockPort clockPort
  ) {
    this.previewSqlGenerator = Objects.requireNonNull(previewSqlGenerator, "previewSqlGenerator is required");
    this.updateExecutor = Objects.requireNonNull(updateExecutor, "updateExecutor is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
  }

  @Override
  public String preview(OperationPlan plan) {
    Objects.requireNonNull(plan, "plan is required");
    return previewSqlGenerator.generateUpdateSql(plan.connectionId());
  }

  @Override
  public ExecutionResult execute(OperationPlan plan) {
    Objects.requireNonNull(plan, "plan is required");
    try {
      updateExecutor.execute(plan.connectionId());
      return new ExecutionResult(plan.id(), true, "Liquibase update completed", clockPort.now());
    } catch (CoreException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Liquibase update failed", exception);
    }
  }

  @FunctionalInterface
  public interface UpdateExecutor {

    void execute(ConnectionId connectionId) throws Exception;
  }
}
