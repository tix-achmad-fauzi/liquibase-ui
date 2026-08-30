package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.util.Objects;

public class OperationPlanner {

  private final MigrationEngine migrationEngine;
  private final ClockPort clockPort;

  public OperationPlanner(MigrationEngine migrationEngine, ClockPort clockPort) {
    this.migrationEngine = Objects.requireNonNull(migrationEngine, "migrationEngine is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
  }

  public OperationPlan planUpdate(ConnectionId connectionId, String previewSql) {
    return new OperationPlan(
        OperationId.random(),
        connectionId,
        OperationType.UPDATE,
        previewSql,
        clockPort.now()
    );
  }

  public OperationPlan planUpdate(ConnectionId connectionId) {
    OperationPlan provisional = new OperationPlan(
        OperationId.random(),
        connectionId,
        OperationType.UPDATE,
        "-- generating preview --",
        clockPort.now()
    );
    String generatedPreview = migrationEngine.preview(provisional);
    return new OperationPlan(
        provisional.id(),
        provisional.connectionId(),
        provisional.type(),
        generatedPreview,
        provisional.createdAt()
    );
  }

  public String preview(OperationPlan plan) {
    return migrationEngine.preview(plan);
  }
}
