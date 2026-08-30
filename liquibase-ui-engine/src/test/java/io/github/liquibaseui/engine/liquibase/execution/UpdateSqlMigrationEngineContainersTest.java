package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ClockPort;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class UpdateSqlMigrationEngineContainersTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  @Container
  static MariaDBContainer<?> mariadb = new MariaDBContainer<>("mariadb:11.4");

  @Test
  void execute_whenPostgresTarget_tracksDdlAndDmlSeparately() throws Exception {
    assertCrossEngineTrackingBehavior(postgres);
  }

  @Test
  void execute_whenMariaDbTarget_tracksDdlAndDmlSeparately() throws Exception {
    assertCrossEngineTrackingBehavior(mariadb);
  }

  private static void assertCrossEngineTrackingBehavior(JdbcDatabaseContainer<?> databaseContainer) throws Exception {
    createTrackingTables(databaseContainer);

    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    ConnectionId connectionId = ConnectionId.random();
    AtomicReference<String> tagName = new AtomicReference<>();
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (id, operationType, eligibleCount, trackingTableName, lockTableName) ->
            insertHistoryRow(databaseContainer, trackingTableName, operationType.name()),
        (id, writtenTagName) -> tagName.set(writtenTagName),
        clock
    );

    OperationPlan ddlPlan = new OperationPlan(
        OperationId.random(),
        connectionId,
        OperationType.DDL_PROMOTION,
        "ALTER TABLE demo ADD COLUMN region VARCHAR(64);",
        clock.now()
    ).withEligibleChangesetCount(1);
    OperationPlan dmlPlan = new OperationPlan(
        OperationId.random(),
        connectionId,
        OperationType.DML_UPDATE,
        "UPDATE demo SET region = 'APAC';",
        clock.now()
    ).withEligibleChangesetCount(1);

    engine.execute(ddlPlan);
    engine.execute(dmlPlan);

    assertThat(rowCount(databaseContainer, "DATABASECHANGELOG")).isEqualTo(1);
    assertThat(rowCount(databaseContainer, "DATABASECHANGELOG_DML")).isEqualTo(1);
    assertThat(tagName.get()).contains("liquibase-ui/" + connectionId.value());
  }

  private static void createTrackingTables(JdbcDatabaseContainer<?> databaseContainer) throws SQLException {
    try (Connection connection = DriverManager.getConnection(
        databaseContainer.getJdbcUrl(),
        databaseContainer.getUsername(),
        databaseContainer.getPassword()
    );
         Statement statement = connection.createStatement()) {
      statement.execute("DROP TABLE IF EXISTS DATABASECHANGELOG");
      statement.execute("DROP TABLE IF EXISTS DATABASECHANGELOG_DML");
      statement.execute(
          "CREATE TABLE DATABASECHANGELOG (" +
              "row_id VARCHAR(64) PRIMARY KEY, " +
              "operation_type VARCHAR(64) NOT NULL)"
      );
      statement.execute(
          "CREATE TABLE DATABASECHANGELOG_DML (" +
              "row_id VARCHAR(64) PRIMARY KEY, " +
              "operation_type VARCHAR(64) NOT NULL)"
      );
    }
  }

  private static void insertHistoryRow(
      JdbcDatabaseContainer<?> databaseContainer,
      String tableName,
      String operationType
  ) throws SQLException {
    String insert = "INSERT INTO " + tableName + " (row_id, operation_type) VALUES (?, ?)";
    try (Connection connection = DriverManager.getConnection(
        databaseContainer.getJdbcUrl(),
        databaseContainer.getUsername(),
        databaseContainer.getPassword()
    );
         PreparedStatement statement = connection.prepareStatement(insert)) {
      statement.setString(1, UUID.randomUUID().toString());
      statement.setString(2, operationType);
      statement.executeUpdate();
    }
  }

  private static int rowCount(JdbcDatabaseContainer<?> databaseContainer, String tableName) throws SQLException {
    String query = "SELECT COUNT(*) FROM " + tableName;
    try (Connection connection = DriverManager.getConnection(
        databaseContainer.getJdbcUrl(),
        databaseContainer.getUsername(),
        databaseContainer.getPassword()
    );
         Statement statement = connection.createStatement();
         ResultSet resultSet = statement.executeQuery(query)) {
      resultSet.next();
      return resultSet.getInt(1);
    }
  }
}
