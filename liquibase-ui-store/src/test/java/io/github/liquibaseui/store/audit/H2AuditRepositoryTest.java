package io.github.liquibaseui.store.audit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class H2AuditRepositoryTest {

  @TempDir
  Path tempDir;

  @Test
  void appendAndFindByConnection_whenEventsPersisted_returnsLatestEntries() {
    H2AuditRepository repository = new H2AuditRepository(tempDir.resolve("audit.mv.db"));
    ConnectionId connectionId = ConnectionId.random();
    OperationId operationId = OperationId.random();
    Instant now = Instant.parse("2026-08-30T12:00:00Z");

    repository.append(new AuditRepository.AuditEvent(
        operationId,
        connectionId,
        "OPERATION_STARTED",
        false,
        "Started",
        now,
        "tester"
    ));
    repository.append(new AuditRepository.AuditEvent(
        operationId,
        connectionId,
        "OPERATION_TERMINAL",
        true,
        "Completed",
        now.plusSeconds(1),
        "tester"
    ));

    var events = repository.findByConnection(connectionId, 10);
    assertThat(events).hasSize(2);
    assertThat(events.getFirst().eventType()).isEqualTo("OPERATION_TERMINAL");
    assertThat(events.get(1).eventType()).isEqualTo("OPERATION_STARTED");
  }

  @Test
  void list_whenEventsPersisted_returnsAppendOnlyEntries() {
    H2AuditRepository repository = new H2AuditRepository(tempDir.resolve("audit.mv.db"));
    ConnectionId connectionId = ConnectionId.random();
    OperationId operationId = OperationId.random();
    Instant now = Instant.parse("2026-08-30T12:00:00Z");

    repository.append(new AuditRepository.AuditEvent(
        operationId,
        connectionId,
        "OPERATION_STARTED",
        false,
        "Started",
        now,
        "tester",
        0,
        "project-id",
        "project-name",
        "env-id",
        "env-name",
        "connection-name",
        "logical-db-id",
        "DDL_PROMOTION",
        "[]",
        "SELECT 1;",
        "sha",
        null,
        null,
        null,
        null,
        "driver-sha",
        "[]",
        "0.1.0",
        1L
    ));

    var events = repository.list(10);
    assertThat(events).hasSize(1);
    assertThat(events.getFirst().projectName()).isEqualTo("project-name");
    assertThat(events.getFirst().operationType()).isEqualTo("DDL_PROMOTION");
  }

  @Test
  void list_whenOverrideAndSqlPersisted_returnsExpectedExportFields() {
    H2AuditRepository repository = new H2AuditRepository(tempDir.resolve("audit.mv.db"));
    ConnectionId connectionId = ConnectionId.random();
    OperationId operationId = OperationId.random();
    Instant now = Instant.parse("2026-08-30T12:00:00Z");

    repository.append(new AuditRepository.AuditEvent(
        operationId,
        connectionId,
        "GATE_OVERRIDE",
        true,
        "override accepted",
        now,
        "tester",
        2,
        "project-id",
        "project-name",
        "env-id",
        "prod",
        "connection-name",
        "logical-db-id",
        "DDL_PROMOTION",
        "[{\"id\":\"12\"}]",
        "UPDATE demo SET active=true;",
        "sha-sql",
        null,
        null,
        "{\"reason\":\"gap\"}",
        "Emergency production fix approved by DBA",
        "driver-sha",
        "[]",
        "0.1.0",
        42L
    ));

    var events = repository.list(10);
    assertThat(events).hasSize(1);
    assertThat(events.getFirst().eventType()).isEqualTo("GATE_OVERRIDE");
    assertThat(events.getFirst().overrideReason()).isEqualTo("Emergency production fix approved by DBA");
    assertThat(events.getFirst().generatedSql()).contains("UPDATE demo");
    assertThat(events.getFirst().durationMs()).isEqualTo(42L);
  }
}
