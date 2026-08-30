package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import java.util.List;

public interface AuditRepository {

  void append(AuditEvent event);

  List<AuditEvent> findByConnection(ConnectionId connectionId, int limit);

  record AuditEvent(
      OperationId operationId,
      ConnectionId connectionId,
      String eventType,
      boolean success,
      String message,
      Instant occurredAt,
      String actor
  ) {
  }
}
