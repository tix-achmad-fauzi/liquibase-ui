package io.github.liquibaseui.engine.liquibase.execution;

import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.service.LockService;
import java.util.Date;
import java.util.Objects;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCommandStep;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.RollbackToDateCommandStep;
import liquibase.command.core.TagCommandStep;
import liquibase.command.core.TagExistsCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.UpdateCountCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.snapshot.SnapshotGeneratorFactory;

/**
 * Executes planned operations with Liquibase as the executor (docs/v7/TECH.md §9.3):
 *
 * <ul>
 *   <li>{@code UPDATE}, {@code DDL_UPDATE}: {@code update}</li>
 *   <li>{@code DML_UPDATE}: {@code update-count} for a selected count (the next pending data fixes),
 *       {@code update} for count 0 (every pending data fix)</li>
 *   <li>{@code DDL_PROMOTION}: {@code update-count} for the eligible count, then the plan's tag or the automatic one</li>
 *   <li>{@code ROLLBACK_TAG/COUNT/DATE}: {@code rollback}, {@code rollback-count},
 *       {@code rollback-to-date} with the plan's {@link RollbackTarget}</li>
 * </ul>
 *
 * <p>{@code RELEASE_LOCK} is not an update: it is delegated to the {@link LockService.LockReleaser}
 * (the Liquibase lock adapter), and refused when none is configured.
 */
public class LiquibaseUpdateExecutor implements UpdateSqlMigrationEngine.UpdateExecutor,
    UpdateSqlMigrationEngine.TagWriter, UpdateSqlMigrationEngine.TagChecker {

  private final LiquibaseCommandRunner runner;
  private final LockService.LockReleaser lockReleaser;

  public LiquibaseUpdateExecutor(LiquibaseCommandRunner runner) {
    this(runner, null);
  }

  public LiquibaseUpdateExecutor(LiquibaseCommandRunner runner, LockService.LockReleaser lockReleaser) {
    this.runner = Objects.requireNonNull(runner, "runner is required");
    this.lockReleaser = lockReleaser;
  }

  @Override
  public void execute(
      ConnectionId connectionId,
      OperationType operationType,
      int eligibleCount,
      String trackingTableName,
      String lockTableName
  ) {
    execute(connectionId, operationType, eligibleCount, trackingTableName, lockTableName, null);
  }

  @Override
  public void execute(
      ConnectionId connectionId,
      OperationType operationType,
      int eligibleCount,
      String trackingTableName,
      String lockTableName,
      RollbackTarget rollbackTarget
  ) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(operationType, "operationType is required");
    if (operationType == OperationType.RELEASE_LOCK) {
      releaseLock(connectionId);
      return;
    }
    if (operationType.rollback()) {
      requireTarget(operationType, rollbackTarget);
    }
    if (operationType == OperationType.DDL_PROMOTION && eligibleCount < 1) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "A promotion needs at least one eligible changeset");
    }
    runner.run(connectionId, operationType, trackingTableName, lockTableName, operation -> {
      CommandScope command = switch (operationType) {
        case UPDATE, DDL_UPDATE -> operation.command(UpdateCommandStep.COMMAND_NAME);
        case DML_UPDATE -> eligibleCount > 0
            ? operation.command(UpdateCountCommandStep.COMMAND_NAME)
                .addArgumentValue(UpdateCountCommandStep.COUNT_ARG, eligibleCount)
            : operation.command(UpdateCommandStep.COMMAND_NAME);
        case DDL_PROMOTION -> operation.command(UpdateCountCommandStep.COMMAND_NAME)
            .addArgumentValue(UpdateCountCommandStep.COUNT_ARG, eligibleCount);
        case ROLLBACK_TAG -> operation.command(RollbackCommandStep.COMMAND_NAME)
            .addArgumentValue(RollbackCommandStep.TAG_ARG, rollbackTarget.tag());
        case ROLLBACK_COUNT -> operation.command(RollbackCountCommandStep.COMMAND_NAME)
            .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, rollbackTarget.count());
        case ROLLBACK_DATE -> operation.command(RollbackToDateCommandStep.COMMAND_NAME)
            .addArgumentValue(RollbackToDateCommandStep.DATE_ARG, Date.from(rollbackTarget.dateUtc()));
        case RELEASE_LOCK -> throw new IllegalStateException("unreachable");
      };
      command.execute();
      return null;
    });
  }

  /** Tags the last applied DDL changeset ({@code DATABASECHANGELOG}). */
  @Override
  public void write(ConnectionId connectionId, String tagName) {
    Objects.requireNonNull(tagName, "tagName is required");
    OperationType type = OperationType.DDL_PROMOTION;
    runner.run(connectionId, type, type.trackingTable(), type.lockTable(), operation -> {
      new CommandScope(TagCommandStep.COMMAND_NAME)
          .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, operation.database())
          .addArgumentValue(TagCommandStep.TAG_ARG, tagName)
          .execute();
      return null;
    });
  }

  /**
   * Liquibase {@code tag-exists} against {@code DATABASECHANGELOG}. The command creates a missing
   * tracking table, and this check runs during preview, so without the table it is not run at all.
   */
  @Override
  public boolean exists(ConnectionId connectionId, String tagName) {
    Objects.requireNonNull(tagName, "tagName is required");
    OperationType type = OperationType.DDL_PROMOTION;
    return runner.run(connectionId, type, type.trackingTable(), type.lockTable(), operation -> {
      if (!SnapshotGeneratorFactory.getInstance().hasDatabaseChangeLogTable(operation.database())) {
        return false;
      }
      return Boolean.TRUE.equals(new CommandScope(TagExistsCommandStep.COMMAND_NAME)
          .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, operation.database())
          .addArgumentValue(TagExistsCommandStep.TAG_ARG, tagName)
          .execute()
          .getResult(TagExistsCommandStep.TAG_EXISTS_RESULT));
    });
  }

  private void releaseLock(ConnectionId connectionId) {
    if (lockReleaser == null) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Lock release runs through the lock service, not update");
    }
    if (!lockReleaser.release(connectionId)) {
      throw new CoreException(ErrorCode.LOCKED, "Lock release did not complete");
    }
  }

  static void requireTarget(OperationType operationType, RollbackTarget target) {
    if (target == null || target.selector().operationType() != operationType) {
      throw new CoreException(
          ErrorCode.VALIDATION_FAILED,
          operationType + " needs its rollback target on the plan; plan the rollback again"
      );
    }
  }
}
