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
          operation_id, connection_id, event_type, event_success, event_message, occurred_at, actor
        ) VALUES (?, ?, ?, ?, ?, ?, ?)
        """;

    try (Connection connection = DriverManager.getConnection(jdbcUrl);
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, event.operationId().value().toString());
      statement.setString(2, event.connectionId().value().toString());
      statement.setString(3, event.eventType());
      statement.setBoolean(4, event.success());
      statement.setString(5, event.message());
      statement.setTimestamp(6, Timestamp.from(event.occurredAt()));
      statement.setString(7, event.actor());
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
        SELECT operation_id, connection_id, event_type, event_success, event_message, occurred_at, actor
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
          events.add(new AuditEvent(
              new OperationId(UUID.fromString(resultSet.getString("operation_id"))),
              new ConnectionId(UUID.fromString(resultSet.getString("connection_id"))),
              resultSet.getString("event_type"),
              resultSet.getBoolean("event_success"),
              resultSet.getString("event_message"),
              resultSet.getTimestamp("occurred_at").toInstant(),
              resultSet.getString("actor")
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
          id BIGINT AUTO_INCREMENT PRIMARY KEY,
          operation_id VARCHAR(64) NOT NULL,
          connection_id VARCHAR(64) NOT NULL,
          event_type VARCHAR(64) NOT NULL,
          event_success BOOLEAN NOT NULL,
          event_message VARCHAR(4000) NOT NULL,
          occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
          actor VARCHAR(256) NOT NULL
        )
        """;

    try (Connection connection = DriverManager.getConnection(jdbcUrl);
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.execute();
    } catch (SQLException exception) {
      throw new IllegalStateException("Failed to initialize audit schema", exception);
    }
  }

  private static String normalizedBasePath(Path file) {
    String absolute = file.toAbsolutePath().normalize().toString();
    if (absolute.endsWith(".mv.db")) {
      return absolute.substring(0, absolute.length() - ".mv.db".length());
    }
    return absolute;
  }
}
