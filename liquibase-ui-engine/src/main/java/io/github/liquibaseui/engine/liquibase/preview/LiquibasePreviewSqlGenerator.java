package io.github.liquibaseui.engine.liquibase.preview;

import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseCommandRunner;
import java.util.Objects;
import liquibase.command.core.UpdateCountCommandStep;
import liquibase.command.core.UpdateCountSqlCommandStep;
import liquibase.command.core.UpdateSqlCommandStep;

/**
 * Mandatory preview through Liquibase {@code update-sql} (docs/v7/TECH.md §9.3): the SQL an update
 * would run, generated without executing it. A promotion, and a DML update of a selected count
 * (the next pending data fixes, v7 Task 23), preview {@code update-count-sql} for the same count they
 * will apply; a DML update with count 0 previews every pending data fix. DDL and DML use their own
 * tracking tables. Rollback previews come from {@code LiquibaseRollbackAdapter}.
 */
public class LiquibasePreviewSqlGenerator implements PreviewSqlGenerator {

  static final String NOTHING_TO_PROMOTE = "-- No eligible changesets to promote";

  private final LiquibaseCommandRunner runner;

  public LiquibasePreviewSqlGenerator(LiquibaseCommandRunner runner) {
    this.runner = Objects.requireNonNull(runner, "runner is required");
  }

  @Override
  public String generateUpdateSql(ConnectionId connectionId) {
    OperationType type = OperationType.DDL_UPDATE;
    return generateUpdateSql(connectionId, type, type.trackingTable(), type.lockTable(), 0);
  }

  @Override
  public String generateUpdateSql(
      ConnectionId connectionId,
      OperationType operationType,
      String trackingTableName,
      String lockTableName
  ) {
    if (operationType == OperationType.DDL_PROMOTION) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "A promotion preview needs the eligible changeset count");
    }
    return generateUpdateSql(connectionId, operationType, trackingTableName, lockTableName, 0);
  }

  @Override
  public String generateUpdateSql(
      ConnectionId connectionId,
      OperationType operationType,
      String trackingTableName,
      String lockTableName,
      int eligibleCount
  ) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(operationType, "operationType is required");
    return switch (operationType) {
      case UPDATE, DDL_UPDATE -> updateSql(connectionId, operationType, trackingTableName, lockTableName);
      case DML_UPDATE -> eligibleCount > 0
          ? updateCountSql(connectionId, operationType, trackingTableName, lockTableName, eligibleCount)
          : updateSql(connectionId, operationType, trackingTableName, lockTableName);
      case DDL_PROMOTION -> eligibleCount == 0
          ? NOTHING_TO_PROMOTE
          : updateCountSql(connectionId, operationType, trackingTableName, lockTableName, eligibleCount);
      case ROLLBACK_TAG, ROLLBACK_COUNT, ROLLBACK_DATE, RELEASE_LOCK -> throw new CoreException(
          ErrorCode.VALIDATION_FAILED, operationType + " has no update-sql preview");
    };
  }

  private String updateSql(ConnectionId connectionId, OperationType operationType, String trackingTableName,
      String lockTableName) {
    return runner.run(connectionId, operationType, trackingTableName, lockTableName,
        operation -> LiquibaseCommandRunner.captureSql(operation, UpdateSqlCommandStep.COMMAND_NAME, command -> {
        }));
  }

  private String updateCountSql(ConnectionId connectionId, OperationType operationType, String trackingTableName,
      String lockTableName, int count) {
    return runner.run(connectionId, operationType, trackingTableName, lockTableName,
        operation -> LiquibaseCommandRunner.captureSql(operation, UpdateCountSqlCommandStep.COMMAND_NAME,
            command -> command.addArgumentValue(UpdateCountCommandStep.COUNT_ARG, count)));
  }
}
