package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class OperationPlannerTest {

  @Test
  void planDmlUpdate_whenCalled_usesDmlOperationTypeAndTables() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine(), fixedClock());
    OperationPlan plan = planner.planDmlUpdate(ConnectionId.random(), "UPDATE demo SET active=true;");

    assertThat(plan.type()).isEqualTo(OperationType.DML_UPDATE);
    assertThat(plan.trackingTableName()).isEqualTo("DATABASECHANGELOG_DML");
    assertThat(plan.lockTableName()).isEqualTo("DATABASECHANGELOGLOCK_DML");
  }

  @Test
  void planUpdate_whenPreviewGenerated_recomputesFingerprintFromGeneratedSql() {
    OperationPlanner planner = new OperationPlanner(new PreviewEngine(), fixedClock());
    OperationPlan plan = planner.planUpdate(ConnectionId.random());

    assertThat(plan.previewSql()).isEqualTo("ALTER TABLE demo ADD COLUMN created_at TIMESTAMP;");
    assertThat(plan.fingerprint()).hasSize(64);
  }

  @Test
  void planRollbackByTag_whenCalled_usesRollbackTagTypeAndDefaultTables() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine(), fixedClock());
    OperationPlan plan = planner.planRollbackByTag(ConnectionId.random(), "rollback SQL");

    assertThat(plan.type()).isEqualTo(OperationType.ROLLBACK_TAG);
    assertThat(plan.trackingTableName()).isEqualTo("DATABASECHANGELOG");
    assertThat(plan.lockTableName()).isEqualTo("DATABASECHANGELOGLOCK");
  }

  @Test
  void planReleaseLock_whenProtected_setsReleaseOperationWithProtectedFlag() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine(), fixedClock());
    OperationPlan plan = planner.planReleaseLock(
        ConnectionId.random(),
        Instant.parse("2026-08-30T11:00:00Z"),
        true
    );

    assertThat(plan.type()).isEqualTo(OperationType.RELEASE_LOCK);
    assertThat(plan.protectedEnvironment()).isTrue();
  }

  private static ClockPort fixedClock() {
    return () -> Instant.parse("2026-08-30T11:00:00Z");
  }

  private static class NoopMigrationEngine implements MigrationEngine {

    @Override
    public String preview(OperationPlan plan) {
      return plan.previewSql();
    }

    @Override
    public ExecutionResult execute(OperationPlan plan) {
      return new ExecutionResult(plan.id(), true, "ok", Instant.parse("2026-08-30T11:00:01Z"));
    }
  }

  private static final class PreviewEngine extends NoopMigrationEngine {
    @Override
    public String preview(OperationPlan plan) {
      return "ALTER TABLE demo ADD COLUMN created_at TIMESTAMP;";
    }
  }
}
