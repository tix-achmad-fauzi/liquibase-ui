package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.OperationFingerprint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ApprovalPolicy;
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
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );

    assertThatThrownBy(() -> service.execute(samplePlan(), false))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void execute_whenPlanIsExpired_throwsPlanStaleError() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );
    OperationPlan plan = new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DDL_UPDATE,
        "SELECT 1;",
        Instant.parse("2026-08-30T09:00:00Z")
    );

    assertThatThrownBy(() -> service.execute(plan, true))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.PLAN_STALE);
  }

  @Test
  void execute_whenFingerprintMismatch_throwsPlanStaleError() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );

    assertThatThrownBy(() -> service.execute(samplePlan(), true, "invalid-fingerprint"))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.PLAN_STALE);
  }

  @Test
  void execute_whenApprovalDenied_throwsGateOverrideRequired() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        plan -> ApprovalPolicy.ApprovalDecision.denied("Awaiting approval from release manager")
    );

    assertThatThrownBy(() -> service.execute(samplePlan(), true))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.GATE_OVERRIDE_REQUIRED);
  }

  @Test
  void execute_whenApprovalDeniedAndFingerprintInvalid_reportsApprovalBeforeFingerprint() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        plan -> ApprovalPolicy.ApprovalDecision.denied("Awaiting approval from release manager")
    );

    assertThatThrownBy(() -> service.execute(samplePlan(), true, "wrong"))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.GATE_OVERRIDE_REQUIRED);
  }

  @Test
  void execute_whenOverrideReasonTooShort_throwsGateOverrideRequired() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );
    OperationPlan original = samplePlan();
    OperationPlan withShortReason = new OperationPlan(
        original.id(),
        original.connectionId(),
        OperationType.DDL_PROMOTION,
        original.previewSql(),
        original.createdAt(),
        original.expiresAt(),
        original.fingerprint(),
        original.previewOpened(),
        original.protectedEnvironment(),
        original.trackingTableName(),
        original.lockTableName(),
        "too short",
        1
    );

    assertThatThrownBy(() -> service.execute(withShortReason, true))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.GATE_OVERRIDE_REQUIRED);
  }

  @Test
  void execute_whenSuccessful_writesStartedAndTerminalAuditEvents() {
    InMemoryAuditRepository auditRepository = new InMemoryAuditRepository();
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        auditRepository,
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );

    ExecutionResult result = service.execute(samplePlan(), true);

    assertThat(result.success()).isTrue();
    assertThat(auditRepository.events).hasSize(2);
    assertThat(auditRepository.events.get(0).eventType()).isEqualTo("OPERATION_STARTED");
    assertThat(auditRepository.events.get(1).eventType()).isEqualTo("OPERATION_SUCCEEDED");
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
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );

    assertThatThrownBy(() -> service.execute(samplePlan(), true))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("boom");

    assertThat(auditRepository.events).hasSize(2);
    assertThat(auditRepository.events.get(1).eventType()).isEqualTo("OPERATION_FAILED");
    assertThat(auditRepository.events.get(1).success()).isFalse();
  }

  @Test
  void execute_whenReleaseLockAndUnprotected_allowsExecutionWithoutPreviewConfirmation() {
    InMemoryAuditRepository auditRepository = new InMemoryAuditRepository();
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        auditRepository,
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );

    ExecutionResult result = service.execute(sampleReleaseLockPlan(false), false);

    assertThat(result.success()).isTrue();
    assertThat(auditRepository.events).hasSize(2);
    assertThat(auditRepository.events.get(1).eventType()).isEqualTo("LOCK_RELEASED");
  }

  @Test
  void execute_whenReleaseLockAndProtectedWithoutConfirmation_throwsGateOverrideRequired() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );

    assertThatThrownBy(() -> service.execute(sampleReleaseLockPlan(true), false))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.GATE_OVERRIDE_REQUIRED);
  }

  @Test
  void execute_whenRollbackPreviewNotOpened_throwsValidationError() {
    ExecutionService service = new ExecutionService(
        new SuccessfulMigrationEngine(),
        new InMemoryAuditRepository(),
        clock(),
        () -> "tester",
        new InMemoryConnectionOperationLock(),
        ApprovalPolicy.allowAll()
    );

    assertThatThrownBy(() -> service.execute(sampleRollbackPlan(false), true))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  private static ClockPort clock() {
    return () -> Instant.parse("2026-08-30T11:00:00Z");
  }

  private static OperationPlan samplePlan() {
    return new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DDL_UPDATE,
        "SELECT 1;",
        Instant.parse("2026-08-30T10:50:00Z")
    );
  }

  private static OperationPlan sampleReleaseLockPlan(boolean protectedEnvironment) {
    OperationId operationId = OperationId.random();
    ConnectionId connectionId = ConnectionId.random();
    Instant createdAt = Instant.parse("2026-08-30T10:50:00Z");
    String previewSql = "LOCK RELEASE";
    return new OperationPlan(
        operationId,
        connectionId,
        OperationType.RELEASE_LOCK,
        previewSql,
        createdAt,
        createdAt.plusSeconds(15 * 60),
        OperationFingerprint.fromCore(operationId, connectionId, OperationType.RELEASE_LOCK, previewSql, createdAt).value(),
        true,
        protectedEnvironment,
        OperationType.RELEASE_LOCK.trackingTable(),
        OperationType.RELEASE_LOCK.lockTable(),
        null,
        0
    );
  }

  private static OperationPlan sampleRollbackPlan(boolean previewOpened) {
    OperationId operationId = OperationId.random();
    ConnectionId connectionId = ConnectionId.random();
    Instant createdAt = Instant.parse("2026-08-30T10:50:00Z");
    String previewSql = "ROLLBACK SQL";
    return new OperationPlan(
        operationId,
        connectionId,
        OperationType.ROLLBACK_TAG,
        previewSql,
        createdAt,
        createdAt.plusSeconds(15 * 60),
        OperationFingerprint.fromCore(operationId, connectionId, OperationType.ROLLBACK_TAG, previewSql, createdAt).value(),
        previewOpened,
        false,
        OperationType.ROLLBACK_TAG.trackingTable(),
        OperationType.ROLLBACK_TAG.lockTable(),
        null,
        1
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
