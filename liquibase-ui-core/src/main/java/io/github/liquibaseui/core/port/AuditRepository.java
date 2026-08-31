package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public interface AuditRepository {

  void append(AuditEvent event);

  List<AuditEvent> findByConnection(ConnectionId connectionId, int limit);

  default List<AuditEvent> list(int limit) {
    throw new UnsupportedOperationException("list(limit) is not implemented by this repository");
  }

  default String sourceId() {
    return "unspecified";
  }

  record AuditEvent(
      OperationId operationId,
      ConnectionId connectionId,
      String eventType,
      boolean success,
      String message,
      Instant occurredAt,
      String actor,
      int eventSequence,
      String projectId,
      String projectName,
      String environmentId,
      String environmentName,
      String connectionName,
      String logicalDatabaseId,
      String operationType,
      String changesetsJson,
      String generatedSql,
      String sqlSha256,
      String errorCode,
      String sanitizedError,
      String gateEvidenceJson,
      String overrideReason,
      String driverSha256,
      String extensionSha256Json,
      String applicationVersion,
      Long durationMs
  ) {

    public AuditEvent {
      Objects.requireNonNull(operationId, "operationId is required");
      Objects.requireNonNull(connectionId, "connectionId is required");
      Objects.requireNonNull(eventType, "eventType is required");
      Objects.requireNonNull(message, "message is required");
      Objects.requireNonNull(occurredAt, "occurredAt is required");
      Objects.requireNonNull(actor, "actor is required");
      if (eventSequence < 0) {
        throw new IllegalArgumentException("eventSequence must be >= 0");
      }
      projectId = optionalNormalized(projectId);
      projectName = optionalNormalized(projectName);
      environmentId = optionalNormalized(environmentId);
      environmentName = optionalNormalized(environmentName);
      connectionName = optionalNormalized(connectionName);
      logicalDatabaseId = optionalNormalized(logicalDatabaseId);
      operationType = optionalNormalized(operationType);
      changesetsJson = optionalNormalized(changesetsJson);
      generatedSql = optionalNormalized(generatedSql);
      sqlSha256 = optionalNormalized(sqlSha256);
      errorCode = optionalNormalized(errorCode);
      sanitizedError = optionalNormalized(sanitizedError);
      gateEvidenceJson = optionalNormalized(gateEvidenceJson);
      overrideReason = optionalNormalized(overrideReason);
      driverSha256 = optionalNormalized(driverSha256);
      extensionSha256Json = optionalNormalized(extensionSha256Json);
      applicationVersion = optionalNormalized(applicationVersion);
    }

    public AuditEvent(
        OperationId operationId,
        ConnectionId connectionId,
        String eventType,
        boolean success,
        String message,
        Instant occurredAt,
        String actor
    ) {
      this(
          operationId,
          connectionId,
          eventType,
          success,
          message,
          occurredAt,
          actor,
          defaultSequence(eventType),
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null
      );
    }

    public UUID eventId() {
      return UUID.nameUUIDFromBytes((
          operationId.value() + ":" + eventSequence + ":" + eventType + ":" + occurredAt
      ).getBytes());
    }

    private static String optionalNormalized(String value) {
      if (value == null) {
        return null;
      }
      String normalized = value.trim();
      return normalized.isEmpty() ? null : normalized;
    }

    private static int defaultSequence(String eventType) {
      if ("OPERATION_STARTED".equalsIgnoreCase(eventType)) {
        return 0;
      }
      return 1;
    }
  }
}
