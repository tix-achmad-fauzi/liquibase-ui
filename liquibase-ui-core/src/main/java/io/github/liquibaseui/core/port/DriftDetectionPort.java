package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.port.SchemaToolsPort.JdbcConnection;
import java.util.List;
import java.util.Objects;

public interface DriftDetectionPort {

  DriftReport detect(DriftRequest request);

  record DriftRequest(JdbcConnection expectedConnection, JdbcConnection actualConnection, String defaultSchemaName) {
    public DriftRequest {
      Objects.requireNonNull(expectedConnection, "expectedConnection is required");
      Objects.requireNonNull(actualConnection, "actualConnection is required");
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
