package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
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

  public ExecutionService(
      MigrationEngine migrationEngine,
      AuditRepository auditRepository,
      ClockPort clockPort,
      OsUserProvider osUserProvider,
      ConnectionOperationLock connectionOperationLock
  ) {
    this.migrationEngine = Objects.requireNonNull(migrationEngine, "migrationEngine is required");
    this.auditRepository = Objects.requireNonNull(auditRepository, "auditRepository is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
    this.osUserProvider = Objects.requireNonNull(osUserProvider, "osUserProvider is required");
    this.connectionOperationLock =
        Objects.requireNonNull(connectionOperationLock, "connectionOperationLock is required");
  }

  public ExecutionResult execute(OperationPlan plan, boolean userConfirmedPreview) {
    if (!userConfirmedPreview) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Preview confirmation is required before update");
    }

    return connectionOperationLock.withLock(plan.connectionId(), () -> {
      auditRepository.append(new AuditRepository.AuditEvent(
          plan.id(),
          plan.connectionId(),
          "OPERATION_STARTED",
          false,
          "Operation started",
          clockPort.now(),
          osUserProvider.currentUser()
      ));

      try {
        ExecutionResult result = migrationEngine.execute(plan);
        auditRepository.append(new AuditRepository.AuditEvent(
            plan.id(),
            plan.connectionId(),
            "OPERATION_TERMINAL",
            result.success(),
            result.message(),
            result.completedAt(),
            osUserProvider.currentUser()
        ));
        return result;
      } catch (RuntimeException exception) {
        auditRepository.append(new AuditRepository.AuditEvent(
            plan.id(),
            plan.connectionId(),
            "OPERATION_TERMINAL",
            false,
            exception.getMessage() == null ? "Operation failed" : exception.getMessage(),
            clockPort.now(),
            osUserProvider.currentUser()
        ));
        throw exception;
      }
    });
  }
}
