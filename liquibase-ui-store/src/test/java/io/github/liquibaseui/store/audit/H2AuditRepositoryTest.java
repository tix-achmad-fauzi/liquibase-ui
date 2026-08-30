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
}
