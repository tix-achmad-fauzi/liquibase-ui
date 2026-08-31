package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ApprovalPolicy;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.ConnectionOperationLock;
import io.github.liquibaseui.core.port.MigrationEngine;
import io.github.liquibaseui.core.port.OsUserProvider;
import java.util.Objects;

public class ExecutionService {

  private final MigrationEngine migrationEngine;
  private final AuditRepository auditRepository;
  private final ClockPort clockPort;
  private final OsUserProvider osUserProvider;
  private final ConnectionOperationLock connectionOperationLock;
  private final ApprovalPolicy approvalPolicy;

  public ExecutionService(
      MigrationEngine migrationEngine,
      AuditRepository auditRepository,
      ClockPort clockPort,
      OsUserProvider osUserProvider,
      ConnectionOperationLock connectionOperationLock,
      ApprovalPolicy approvalPolicy
  ) {
    this.migrationEngine = Objects.requireNonNull(migrationEngine, "migrationEngine is required");
    this.auditRepository = Objects.requireNonNull(auditRepository, "auditRepository is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
    this.osUserProvider = Objects.requireNonNull(osUserProvider, "osUserProvider is required");
    this.connectionOperationLock =
        Objects.requireNonNull(connectionOperationLock, "connectionOperationLock is required");
    this.approvalPolicy = Objects.requireNonNull(approvalPolicy, "approvalPolicy is required");
  }

  public ExecutionResult execute(OperationPlan plan, boolean userConfirmedPreview) {
    return execute(plan, userConfirmedPreview, plan.fingerprint());
  }

  public ExecutionResult execute(OperationPlan plan, boolean userConfirmedPreview, String observedFingerprint) {
    Objects.requireNonNull(plan, "plan is required");
    if (plan.type().requiresPreviewConfirmation() && !userConfirmedPreview) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Preview confirmation is required before update");
    }
    if (plan.type().requiresPreviewConfirmation()
        && plan.type().rollback()
        && !plan.previewOpened()) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Rollback preview must be opened before execution");
    }
    if (!plan.type().requiresPreviewConfirmation()
        && plan.protectedEnvironment()
        && !userConfirmedPreview) {
      throw new CoreException(
          ErrorCode.GATE_OVERRIDE_REQUIRED,
          "Protected environments require explicit confirmation before lock release"
      );
    }
    if (plan.expiredAt(clockPort.now())) {
      throw new CoreException(ErrorCode.PLAN_STALE, "Operation plan is stale and must be regenerated");
    }
    if (plan.overrideReason() != null) {
      int length = plan.overrideReason().trim().length();
      if (length < 20 || length > 1000) {
        throw new CoreException(ErrorCode.GATE_OVERRIDE_REQUIRED, "Override reason must be 20-1000 characters");
      }
    }
    ApprovalPolicy.ApprovalDecision decision = approvalPolicy.evaluate(plan);
    if (!decision.approved()) {
      throw new CoreException(ErrorCode.GATE_OVERRIDE_REQUIRED, decision.reason());
    }
    if (observedFingerprint == null || !plan.fingerprint().equals(observedFingerprint.trim())) {
      throw new CoreException(ErrorCode.PLAN_STALE, "Operation plan fingerprint mismatch");
    }

    return connectionOperationLock.withLock(plan.connectionId(), () -> {
      auditRepository.append(auditEvent(plan, 0, "OPERATION_STARTED", false, "Operation started", clockPort.now()));

      try {
        ExecutionResult result = migrationEngine.execute(plan, observedFingerprint);
        String eventType = result.success()
            ? (plan.type() == io.github.liquibaseui.core.domain.operation.OperationType.RELEASE_LOCK
            ? "LOCK_RELEASED"
            : "OPERATION_SUCCEEDED")
            : "OPERATION_FAILED";
        auditRepository.append(auditEvent(
            plan,
            1,
            eventType,
            result.success(),
            result.message(),
            result.completedAt()
        ));
        return result;
      } catch (RuntimeException exception) {
        auditRepository.append(auditEvent(
            plan,
            1,
            "OPERATION_FAILED",
            false,
            exception.getMessage() == null ? "Operation failed" : exception.getMessage(),
            clockPort.now()
        ));
        throw exception;
      }
    });
  }

  private AuditRepository.AuditEvent auditEvent(
      OperationPlan plan,
      int eventSequence,
      String eventType,
      boolean success,
      String message,
      java.time.Instant occurredAt
  ) {
    return new AuditRepository.AuditEvent(
        plan.id(),
        plan.connectionId(),
        eventType,
        success,
        message,
        occurredAt,
        osUserProvider.currentUser(),
        eventSequence,
        null,
        null,
        null,
        null,
        null,
        null,
        plan.type().name(),
        null,
        plan.previewSql(),
        null,
        null,
        null,
        null,
        plan.overrideReason(),
        null,
        null,
        null,
        null
    );
  }
}
