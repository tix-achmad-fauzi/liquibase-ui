package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.ConnectionOperationLock;
import io.github.liquibaseui.core.port.MigrationEngine;
import io.github.liquibaseui.core.port.OsUserProvider;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExecutionServiceTest {

  @Test
  void execute_whenPreviewNotConfirmed_throwsValidationError() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock()
    );

    assertThatThrownBy(() -> service.execute(samplePlan(), false))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void execute_whenSuccessful_writesStartedAndTerminalAuditEvents() {
    InMemoryAuditRepository auditRepository = new InMemoryAuditRepository();
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        auditRepository,
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock()
    );

    ExecutionResult result = service.execute(samplePlan(), true);

    assertThat(result.success()).isTrue();
    assertThat(auditRepository.events).hasSize(2);
    assertThat(auditRepository.events.get(0).eventType()).isEqualTo("OPERATION_STARTED");
    assertThat(auditRepository.events.get(1).eventType()).isEqualTo("OPERATION_TERMINAL");
    assertThat(auditRepository.events.get(1).success()).isTrue();
  }

  @Test
  void execute_whenEngineFails_writesFailureTerminalEvent() {
    InMemoryAuditRepository auditRepository = new InMemoryAuditRepository();
    ExecutionService service = new ExecutionService(
        new FailingMigrationEngine(),
        auditRepository,
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock()
    );

    assertThatThrownBy(() -> service.execute(samplePlan(), true))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("boom");

    assertThat(auditRepository.events).hasSize(2);
    assertThat(auditRepository.events.get(1).eventType()).isEqualTo("OPERATION_TERMINAL");
    assertThat(auditRepository.events.get(1).success()).isFalse();
  }

  private static ClockPort clock() {
    return () -> Instant.parse("2026-08-30T11:00:00Z");
  }

  private static OperationPlan samplePlan() {
    return new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.UPDATE,
        "SELECT 1;",
        Instant.parse("2026-08-30T10:00:00Z")
    );
  }

  private static final class SuccessfulMigrationEngine implements MigrationEngine {
    @Override
    public String preview(OperationPlan plan) {
      return plan.previewSql();
    }

    @Override
    public ExecutionResult execute(OperationPlan plan) {
      return new ExecutionResult(plan.id(), true, "ok", Instant.parse("2026-08-30T11:00:01Z"));
    }
  }

  private static final class FailingMigrationEngine implements MigrationEngine {
    @Override
    public String preview(OperationPlan plan) {
      return plan.previewSql();
    }

    @Override
    public ExecutionResult execute(OperationPlan plan) {
      throw new IllegalStateException("boom");
    }
  }

  private static final class InMemoryAuditRepository implements AuditRepository {

    private final List<AuditEvent> events = new ArrayList<>();

    @Override
    public void append(AuditEvent event) {
      events.add(event);
    }

    @Override
    public List<AuditEvent> findByConnection(ConnectionId connectionId, int limit) {
      return events;
    }
  }
}
