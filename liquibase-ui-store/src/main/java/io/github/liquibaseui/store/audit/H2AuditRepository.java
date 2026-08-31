package io.github.liquibaseui.store.audit;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class H2AuditRepository implements AuditRepository {

  private final String jdbcUrl;

  public H2AuditRepository(Path databaseFile) {
    Objects.requireNonNull(databaseFile, "databaseFile is required");
    this.jdbcUrl = "jdbc:h2:file:" + normalizedBasePath(databaseFile) + ";AUTO_SERVER=TRUE";
    initializeSchema();
  }

  @Override
  public void append(AuditEvent event) {
    Objects.requireNonNull(event, "event is required");
    String sql = """
        INSERT INTO audit_event (
          event_id, operation_id, event_sequence, event_type, occurred_at, os_user,
          project_id, project_name, environment_id, environment_name, connection_id, connection_name,
          logical_database_id, operation_type, changesets_json, generated_sql, sql_sha256, outcome,
          error_code, sanitized_error, gate_evidence_json, override_reason, driver_sha256,
          extension_sha256_json, application_version, duration_ms
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    try (Connection connection = DriverManager.getConnection(jdbcUrl);
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, event.eventId().toString());
      statement.setString(2, event.operationId().value().toString());
      statement.setInt(3, event.eventSequence());
      statement.setString(4, event.eventType());
      statement.setTimestamp(5, Timestamp.from(event.occurredAt()));
      statement.setString(6, event.actor());
      statement.setString(7, event.projectId());
      statement.setString(8, event.projectName());
      statement.setString(9, event.environmentId());
      statement.setString(10, event.environmentName());
      statement.setString(11, event.connectionId().value().toString());
      statement.setString(12, event.connectionName());
      statement.setString(13, event.logicalDatabaseId());
      statement.setString(14, event.operationType());
      statement.setString(15, event.changesetsJson());
      statement.setString(16, event.generatedSql());
      statement.setString(17, event.sqlSha256());
      statement.setString(18, event.success() ? "SUCCESS" : "FAILED");
      statement.setString(19, event.errorCode());
      statement.setString(20, event.sanitizedError() == null ? event.message() : event.sanitizedError());
      statement.setString(21, event.gateEvidenceJson());
      statement.setString(22, event.overrideReason());
      statement.setString(23, event.driverSha256());
      statement.setString(24, event.extensionSha256Json());
      statement.setString(25, event.applicationVersion() == null ? "unknown" : event.applicationVersion());
      if (event.durationMs() == null) {
        statement.setObject(26, null);
      } else {
        statement.setLong(26, event.durationMs());
      }
      statement.executeUpdate();
    } catch (SQLException exception) {
      throw new IllegalStateException("Failed to append audit event", exception);
    }
  }

  @Override
  public List<AuditEvent> findByConnection(ConnectionId connectionId, int limit) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1");
    }

    String sql = """
        SELECT event_id, operation_id, event_sequence, event_type, occurred_at, os_user,
               project_id, project_name, environment_id, environment_name, connection_id, connection_name,
               logical_database_id, operation_type, changesets_json, generated_sql, sql_sha256, outcome,
               error_code, sanitized_error, gate_evidence_json, override_reason, driver_sha256,
               extension_sha256_json, application_version, duration_ms
        FROM audit_event
        WHERE connection_id = ?
        ORDER BY occurred_at DESC
        LIMIT ?
        """;

    try (Connection connection = DriverManager.getConnection(jdbcUrl);
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, connectionId.value().toString());
      statement.setInt(2, limit);
      try (ResultSet resultSet = statement.executeQuery()) {
        List<AuditEvent> events = new ArrayList<>();
        while (resultSet.next()) {
          String outcome = resultSet.getString("outcome");
          events.add(new AuditEvent(
              new OperationId(UUID.fromString(resultSet.getString("operation_id"))),
              new ConnectionId(UUID.fromString(resultSet.getString("connection_id"))),
              resultSet.getString("event_type"),
              "SUCCESS".equalsIgnoreCase(outcome),
              resultSet.getString("sanitized_error"),
              resultSet.getTimestamp("occurred_at").toInstant(),
              resultSet.getString("os_user"),
              resultSet.getInt("event_sequence"),
              resultSet.getString("project_id"),
              resultSet.getString("project_name"),
              resultSet.getString("environment_id"),
              resultSet.getString("environment_name"),
              resultSet.getString("connection_name"),
              resultSet.getString("logical_database_id"),
              resultSet.getString("operation_type"),
              resultSet.getString("changesets_json"),
              resultSet.getString("generated_sql"),
              resultSet.getString("sql_sha256"),
              resultSet.getString("error_code"),
              resultSet.getString("sanitized_error"),
              resultSet.getString("gate_evidence_json"),
              resultSet.getString("override_reason"),
              resultSet.getString("driver_sha256"),
              resultSet.getString("extension_sha256_json"),
              resultSet.getString("application_version"),
              resultSet.getObject("duration_ms", Long.class)
          ));
        }
        return List.copyOf(events);
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("Failed to query audit events", exception);
    }
  }

  private void initializeSchema() {
    String sql = """
        CREATE TABLE IF NOT EXISTS audit_event (
          event_id VARCHAR(64) PRIMARY KEY,
          operation_id VARCHAR(64) NOT NULL,
          event_sequence INT NOT NULL,
          event_type VARCHAR(64) NOT NULL,
          occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
          os_user VARCHAR(256) NOT NULL,
          project_id VARCHAR(64),
          project_name VARCHAR(256),
          environment_id VARCHAR(64),
          environment_name VARCHAR(256),
          connection_id VARCHAR(64) NOT NULL,
          connection_name VARCHAR(256),
          logical_database_id VARCHAR(64),
          operation_type VARCHAR(64),
          changesets_json CLOB,
          generated_sql CLOB,
          sql_sha256 VARCHAR(128),
          outcome VARCHAR(64),
          error_code VARCHAR(128),
          sanitized_error CLOB,
          gate_evidence_json CLOB,
          override_reason CLOB,
          driver_sha256 VARCHAR(128),
          extension_sha256_json CLOB,
          application_version VARCHAR(64),
          duration_ms BIGINT,
          UNIQUE (operation_id, event_sequence)
        )
        """;

    try (Connection connection = DriverManager.getConnection(jdbcUrl);
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.execute();
    } catch (SQLException exception) {
      throw new IllegalStateException("Failed to initialize audit schema", exception);
    }
  }

  @Override
  public List<AuditEvent> list(int limit) {
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1");
    }
    String sql = """
        SELECT event_id, operation_id, event_sequence, event_type, occurred_at, os_user,
               project_id, project_name, environment_id, environment_name, connection_id, connection_name,
               logical_database_id, operation_type, changesets_json, generated_sql, sql_sha256, outcome,
               error_code, sanitized_error, gate_evidence_json, override_reason, driver_sha256,
               extension_sha256_json, application_version, duration_ms
        FROM audit_event
        ORDER BY occurred_at DESC
        LIMIT ?
        """;
    try (Connection connection = DriverManager.getConnection(jdbcUrl);
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setInt(1, limit);
      try (ResultSet resultSet = statement.executeQuery()) {
        List<AuditEvent> events = new ArrayList<>();
        while (resultSet.next()) {
          String outcome = resultSet.getString("outcome");
          events.add(new AuditEvent(
              new OperationId(UUID.fromString(resultSet.getString("operation_id"))),
              new ConnectionId(UUID.fromString(resultSet.getString("connection_id"))),
              resultSet.getString("event_type"),
              "SUCCESS".equalsIgnoreCase(outcome),
              resultSet.getString("sanitized_error"),
              resultSet.getTimestamp("occurred_at").toInstant(),
              resultSet.getString("os_user"),
              resultSet.getInt("event_sequence"),
              resultSet.getString("project_id"),
              resultSet.getString("project_name"),
              resultSet.getString("environment_id"),
              resultSet.getString("environment_name"),
              resultSet.getString("connection_name"),
              resultSet.getString("logical_database_id"),
              resultSet.getString("operation_type"),
              resultSet.getString("changesets_json"),
              resultSet.getString("generated_sql"),
              resultSet.getString("sql_sha256"),
              resultSet.getString("error_code"),
              resultSet.getString("sanitized_error"),
              resultSet.getString("gate_evidence_json"),
              resultSet.getString("override_reason"),
              resultSet.getString("driver_sha256"),
              resultSet.getString("extension_sha256_json"),
              resultSet.getString("application_version"),
              resultSet.getObject("duration_ms", Long.class)
          ));
        }
        return List.copyOf(events);
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("Failed to list audit events", exception);
    }
  }

  private static String normalizedBasePath(Path file) {
    String absolute = file.toAbsolutePath().normalize().toString();
    if (absolute.endsWith(".mv.db")) {
      return absolute.substring(0, absolute.length() - ".mv.db".length());
    }
    return absolute;
  }

  @Override
  public String sourceId() {
    return "local-h2";
  }
}
