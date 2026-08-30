package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditServiceTest {

  @Test
  void exportCsv_whenMessageStartsWithFormulaPrefix_escapesCell() {
    AuditService service = new AuditService(new InMemoryAuditRepository());
    AuditRepository.AuditEvent event = new AuditRepository.AuditEvent(
        OperationId.random(),
        ConnectionId.random(),
        "OPERATION_FAILED",
        false,
        "=cmd|' /C calc'!A0 token=abc",
        Instant.parse("2026-08-30T12:00:00Z"),
        "tester"
    );

    String csv = service.exportCsv(List.of(event));

    assertThat(csv).contains("\"'=cmd|' /C calc'!A0 token=***\"");
  }

  @Test
  void exportJson_whenEventProvided_outputsUtcIsoTimestamp() {
    AuditService service = new AuditService(new InMemoryAuditRepository());
    AuditRepository.AuditEvent event = new AuditRepository.AuditEvent(
        OperationId.random(),
        ConnectionId.random(),
        "OPERATION_SUCCEEDED",
        true,
        "done",
        Instant.parse("2026-08-30T12:00:00Z"),
        "tester"
    );

    String json = service.exportJson(List.of(event));

    assertThat(json).contains("\"schemaVersion\":\"v2\"");
    assertThat(json).contains("2026-08-30T12:00:00Z");
    assertThat(json).contains("\"outcome\":\"SUCCESS\"");
  }

  private static final class InMemoryAuditRepository implements AuditRepository {
    @Override
    public void append(AuditEvent event) {
    }

    @Override
    public List<AuditEvent> findByConnection(ConnectionId connectionId, int limit) {
      return List.of();
    }
  }
}
