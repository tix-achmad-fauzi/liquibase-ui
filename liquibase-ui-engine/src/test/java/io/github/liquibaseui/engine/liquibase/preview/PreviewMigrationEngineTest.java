package io.github.liquibaseui.engine.liquibase.preview;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ClockPort;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PreviewMigrationEngineTest {

  @Test
  void preview_whenRequested_returnsGeneratedUpdateSql() {
    ClockPort clock = () -> Instant.parse("2026-08-30T10:00:00Z");
    PreviewMigrationEngine engine = new PreviewMigrationEngine(
        connectionId -> "ALTER TABLE demo ADD COLUMN created_at TIMESTAMP;",
        clock
    );

    OperationPlan plan = new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.UPDATE,
        "-- placeholder --",
        clock.now()
    );

    String preview = engine.preview(plan);
    assertThat(preview).contains("ALTER TABLE demo");
  }
}
