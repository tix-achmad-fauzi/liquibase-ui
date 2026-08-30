package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ClockPort;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class UpdateSqlMigrationEngineTest {

  @Test
  void execute_whenUpdateRunnerSucceeds_returnsSuccessResult() {
    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        connectionId -> {
        },
        clock
    );

    var result = engine.execute(plan(clock));
    assertThat(result.success()).isTrue();
    assertThat(result.message()).contains("completed");
  }

  @Test
  void execute_whenUpdateRunnerFails_throwsTypedCoreException() {
    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        connectionId -> {
          throw new IllegalStateException("boom");
        },
        clock
    );

    assertThatThrownBy(() -> engine.execute(plan(clock)))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.UNEXPECTED_ENGINE_ERROR);
  }

  private static OperationPlan plan(ClockPort clockPort) {
    return new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.UPDATE,
        "SELECT 1;",
        clockPort.now()
    );
  }
}
