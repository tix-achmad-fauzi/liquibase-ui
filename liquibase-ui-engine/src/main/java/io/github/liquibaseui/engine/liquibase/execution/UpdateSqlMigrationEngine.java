package io.github.liquibaseui.engine.liquibase.execution;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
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
  private final TagWriter tagWriter;
  private final TagChecker tagChecker;
  private final ClockPort clockPort;

  public UpdateSqlMigrationEngine(
      PreviewSqlGenerator previewSqlGenerator,
      UpdateExecutor updateExecutor,
      TagWriter tagWriter,
      TagChecker tagChecker,
      ClockPort clockPort
  ) {
    this.previewSqlGenerator = Objects.requireNonNull(previewSqlGenerator, "previewSqlGenerator is required");
    this.updateExecutor = Objects.requireNonNull(updateExecutor, "updateExecutor is required");
    this.tagWriter = Objects.requireNonNull(tagWriter, "tagWriter is required");
    this.tagChecker = Objects.requireNonNull(tagChecker, "tagChecker is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
  }

  /** Without a tag checker: a plan carrying a user tag is refused, never written unchecked. */
  public UpdateSqlMigrationEngine(
      PreviewSqlGenerator previewSqlGenerator,
      UpdateExecutor updateExecutor,
      TagWriter tagWriter,
      ClockPort clockPort
  ) {
    this(previewSqlGenerator, updateExecutor, tagWriter, (connectionId, tagName) -> {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Promotion tags are not supported here");
    }, clockPort);
  }

  public UpdateSqlMigrationEngine(
      PreviewSqlGenerator previewSqlGenerator,
      UpdateExecutor updateExecutor,
      ClockPort clockPort
  ) {
    this(previewSqlGenerator, updateExecutor, (connectionId, tagName) -> {
    }, clockPort);
  }

  @Override
  public String preview(OperationPlan plan) {
    Objects.requireNonNull(plan, "plan is required");
    requireNewTag(plan);
    String sql = previewSqlGenerator.generateUpdateSql(
        plan.connectionId(),
        plan.type(),
        plan.trackingTableName(),
        plan.lockTableName(),
        plan.eligibleChangesetCount()
    );
    if (plan.promotionTag() == null) {
      return sql;
    }
    return sql.stripTrailing()
        + "\n-- liquibase-ui: tag \"" + plan.promotionTag() + "\" will be applied after the update\n";
  }

  @Override
  public ExecutionResult execute(OperationPlan plan) {
    Objects.requireNonNull(plan, "plan is required");
    if (plan.type().dml()) {
      if (!"DATABASECHANGELOG_DML".equals(plan.trackingTableName())
          || !"DATABASECHANGELOGLOCK_DML".equals(plan.lockTableName())) {
        throw new CoreException(
            ErrorCode.VALIDATION_FAILED,
            "DML execution must use DATABASECHANGELOG_DML and DATABASECHANGELOGLOCK_DML"
        );
      }
    }

    int eligibleCount = plan.eligibleChangesetCount();
    if (plan.type() == OperationType.DDL_PROMOTION && eligibleCount == 0) {
      return new ExecutionResult(plan.id(), true, "No eligible changesets to promote", clockPort.now());
    }

    requireNewTag(plan);
    try {
      updateExecutor.execute(
          plan.connectionId(),
          plan.type(),
          eligibleCount,
          plan.trackingTableName(),
          plan.lockTableName(),
          plan.rollbackTarget()
      );
      String message = "Liquibase update completed";
      if (plan.type() == OperationType.DDL_PROMOTION) {
        String tag = plan.promotionTag() != null ? plan.promotionTag() : runtimeTag(plan);
        tagWriter.write(plan.connectionId(), tag);
        message += "; tagged " + tag;
      }
      return new ExecutionResult(plan.id(), true, message, clockPort.now());
    } catch (CoreException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Liquibase update failed", exception);
    }
  }

  /** A user tag must not exist on the target yet; checked at preview and again before the update. */
  private void requireNewTag(OperationPlan plan) {
    if (plan.promotionTag() == null) {
      return;
    }
    boolean exists;
    try {
      exists = tagChecker.exists(plan.connectionId(), plan.promotionTag());
    } catch (CoreException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Liquibase tag-exists failed", exception);
    }
    if (exists) {
      throw new CoreException(ErrorCode.TAG_EXISTS, "Tag already exists on the target: " + plan.promotionTag());
    }
  }

  private String runtimeTag(OperationPlan plan) {
    return "liquibase-ui/" + plan.connectionId().value() + "/" + clockPort.now() + "/" + plan.id().value();
  }

  @FunctionalInterface
  public interface UpdateExecutor {

    void execute(
        ConnectionId connectionId,
        io.github.liquibaseui.core.domain.operation.OperationType operationType,
        int eligibleCount,
        String trackingTableName,
        String lockTableName
    ) throws Exception;

    /** With the plan's rollback target ({@code null} for non-rollback types). */
    default void execute(
        ConnectionId connectionId,
        io.github.liquibaseui.core.domain.operation.OperationType operationType,
        int eligibleCount,
        String trackingTableName,
        String lockTableName,
        io.github.liquibaseui.core.domain.operation.RollbackTarget rollbackTarget
    ) throws Exception {
      execute(connectionId, operationType, eligibleCount, trackingTableName, lockTableName);
    }
  }

  @FunctionalInterface
  public interface TagChecker {
    boolean exists(ConnectionId connectionId, String tagName) throws Exception;
  }

  @FunctionalInterface
  public interface TagWriter {
    void write(ConnectionId connectionId, String tagName) throws Exception;
  }
}
