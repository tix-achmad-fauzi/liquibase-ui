package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationFingerprint;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.time.Instant;
import java.util.Objects;

public class OperationPlanner {

  private final MigrationEngine migrationEngine;
  private final ClockPort clockPort;

  public OperationPlanner(MigrationEngine migrationEngine, ClockPort clockPort) {
    this.migrationEngine = Objects.requireNonNull(migrationEngine, "migrationEngine is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
  }

  public OperationPlan planUpdate(ConnectionId connectionId, String previewSql) {
    return createPlan(connectionId, OperationType.DDL_UPDATE, previewSql, clockPort.now());
  }

  public OperationPlan planUpdate(ConnectionId connectionId) {
    OperationPlan provisional = new OperationPlan(
        OperationId.random(),
        connectionId,
        OperationType.DDL_UPDATE,
        "-- generating preview --",
        clockPort.now()
    );
    String generatedPreview = migrationEngine.preview(provisional);
    return new OperationPlan(
        provisional.id(),
        provisional.connectionId(),
        provisional.type(),
        generatedPreview,
        provisional.createdAt(),
        provisional.expiresAt(),
        OperationFingerprint.fromCore(
            provisional.id(),
            provisional.connectionId(),
            provisional.type(),
            generatedPreview,
            provisional.createdAt()
        ).value(),
        provisional.previewOpened(),
        provisional.protectedEnvironment(),
        provisional.trackingTableName(),
        provisional.lockTableName(),
        provisional.overrideReason(),
        provisional.eligibleChangesetCount()
    );
  }

  public OperationPlan planDmlUpdate(ConnectionId connectionId, String previewSql) {
    return createPlan(connectionId, OperationType.DML_UPDATE, previewSql, clockPort.now());
  }

  public OperationPlan planRollbackByTag(ConnectionId connectionId, String previewSql) {
    return createPlan(connectionId, OperationType.ROLLBACK_TAG, previewSql, clockPort.now());
  }

  public OperationPlan planRollbackByCount(ConnectionId connectionId, String previewSql) {
    return createPlan(connectionId, OperationType.ROLLBACK_COUNT, previewSql, clockPort.now());
  }

  public OperationPlan planRollbackByDate(ConnectionId connectionId, String previewSql) {
    return createPlan(connectionId, OperationType.ROLLBACK_DATE, previewSql, clockPort.now());
  }

  public OperationPlan planReleaseLock(ConnectionId connectionId, Instant createdAt, boolean protectedEnvironment) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(createdAt, "createdAt is required");
    OperationPlan basePlan = createPlan(connectionId, OperationType.RELEASE_LOCK, "LOCK RELEASE", createdAt);
    return new OperationPlan(
        basePlan.id(),
        basePlan.connectionId(),
        basePlan.type(),
        basePlan.previewSql(),
        basePlan.createdAt(),
        basePlan.expiresAt(),
        basePlan.fingerprint(),
        basePlan.previewOpened(),
        protectedEnvironment,
        basePlan.trackingTableName(),
        basePlan.lockTableName(),
        basePlan.overrideReason(),
        basePlan.eligibleChangesetCount()
    );
  }

  public String preview(OperationPlan plan) {
    return migrationEngine.preview(plan);
  }

  private static OperationPlan createPlan(
      ConnectionId connectionId,
      OperationType operationType,
      String previewSql,
      Instant createdAt
  ) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(operationType, "operationType is required");
    return new OperationPlan(
        OperationId.random(),
        connectionId,
        operationType,
        previewSql,
        createdAt
    );
  }
}
