package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.util.List;
import java.util.Objects;

public interface DriftDetectionPort {

  DriftReport detect(DriftRequest request);

  /** Connections of the open project by id; the engine resolves them (no URL or password here). */
  record DriftRequest(ConnectionId expectedConnectionId, ConnectionId actualConnectionId, String defaultSchemaName) {
    public DriftRequest {
      Objects.requireNonNull(expectedConnectionId, "expectedConnectionId is required");
      Objects.requireNonNull(actualConnectionId, "actualConnectionId is required");
    }
  }

  record DriftItem(String objectType, String objectName, String detail) {
    public DriftItem {
      objectType = normalized(objectType, "objectType");
      objectName = normalized(objectName, "objectName");
      detail = normalized(detail, "detail");
    }
  }

  record DriftReport(boolean driftDetected, List<DriftItem> items, String summary) {
    public DriftReport {
      items = List.copyOf(Objects.requireNonNull(items, "items are required"));
      summary = normalized(summary, "summary");
    }
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }
}
