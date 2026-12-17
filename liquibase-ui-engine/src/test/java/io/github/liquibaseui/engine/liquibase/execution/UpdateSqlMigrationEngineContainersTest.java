package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.StatusService;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.jdbc.PostgresqlEngineAdapter;
import io.github.liquibaseui.engine.liquibase.preview.LiquibasePreviewSqlGenerator;
import io.github.liquibaseui.engine.liquibase.status.LiquibaseDatabaseStateReader;
import io.github.liquibaseui.engine.liquibase.status.LiquibaseStatusSuppliers;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import io.github.liquibaseui.engine.tunnel.JschSshTunnelGateway;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class UpdateSqlMigrationEngineContainersTest {

  private static final String TAGGED_CHANGELOG = """
      databaseChangeLog:
        - changeSet:
            id: 1-customer
            author: lbui
            changes:
              - createTable:
                  tableName: customer
                  columns:
                    - column: {name: id, type: INT}
        - changeSet:
            id: 2-orders
            author: lbui
            changes:
              - createTable:
                  tableName: orders
                  columns:
                    - column: {name: id, type: INT}
      """;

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

  @Test
  void promotion_whenUserTagGiven_writesItRefusesItsReuseAndRollsBackToIt(
      @TempDir Path projectRoot, @TempDir Path drivers) throws Exception {
    Files.createDirectories(projectRoot.resolve("db"));
    Files.writeString(projectRoot.resolve("db/changelog.yaml"), TAGGED_CHANGELOG);
    Files.copy(Path.of(org.postgresql.Driver.class.getProtectionDomain().getCodeSource().getLocation().toURI()),
        drivers.resolve("postgresql.jar"));
    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactId driverId = registry.scan(drivers, null).drivers().getFirst().id();
    String databaseName = "lbui_tag";
    execute(postgres, "CREATE DATABASE " + databaseName);

    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(), "pg", EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(postgres.getHost(), postgres.getMappedPort(5432), databaseName, null),
        postgres.getUsername(), CredentialId.random(), driverId);
    LiquibaseCommandRunner runner = new LiquibaseCommandRunner(new LiquibaseConnectionRuntime(
        id -> Optional.of(new ConnectionDescriptorLookup.ResolvedConnection(
            projectRoot, connection, new ChangelogRoots(Path.of("db/changelog.yaml"), null))),
        fixedPassword(postgres.getPassword()),
        registry,
        List.of(new PostgresqlEngineAdapter()),
        new JschSshTunnelGateway(),
        new ConnectionFailureClassifier()));
    LiquibaseUpdateExecutor executor = new LiquibaseUpdateExecutor(runner);
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        new LiquibasePreviewSqlGenerator(runner), executor, executor, executor, Instant::now);
    OperationPlanner planner = new OperationPlanner(engine, Instant::now);
    ConnectionId id = connection.id();

    OperationPlan promotion = planner.planPromotion(id, 1, null, "release-1");
    assertThat(promotion.previewSql()).contains("tag \"release-1\" will be applied");
    assertThat(query(postgres, databaseName,
        "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'databasechangelog'"))
        .as("preview does not create the tracking table").isEqualTo("0");

    assertThat(engine.execute(promotion).message()).endsWith("tagged release-1");
    assertThat(executor.exists(id, "release-1")).isTrue();
    LiquibaseStatusSuppliers suppliers = new LiquibaseStatusSuppliers(runner);
    StatusService statusService = new StatusService(new LiquibaseDatabaseStateReader(
        value -> suppliers.status(value, ChangelogRoots.DDL_TRACKING_TABLE),
        value -> suppliers.history(value, ChangelogRoots.DDL_TRACKING_TABLE)));
    assertThat(statusService.tags(id)).containsExactly("release-1");
    assertThatThrownBy(() -> planner.planPromotion(id, 1, null, "release-1"))
        .isInstanceOf(CoreException.class).extracting("code").isEqualTo(ErrorCode.TAG_EXISTS);

    engine.execute(planner.planUpdate(id));
    engine.execute(planner.planRollback(id, RollbackTarget.byTag("release-1"), "-- rollback to release-1"));

    assertThat(query(postgres, databaseName, "SELECT string_agg(id, ',') FROM databasechangelog"))
        .isEqualTo("1-customer");
  }

  private static SecretStore fixedPassword(String password) {
    return new SecretStore() {
      @Override
      public void unlock(char[] masterPassword, Duration inactivityTimeout) {
      }

      @Override
      public void lock() {
      }

      @Override
      public boolean isUnlocked() {
        return true;
      }

      @Override
      public void put(CredentialId credentialId, char[] secret) {
      }

      @Override
      public Optional<char[]> get(CredentialId credentialId) {
        return Optional.of(password.toCharArray());
      }

      @Override
      public void delete(CredentialId credentialId) {
      }
    };
  }

  private static void execute(JdbcDatabaseContainer<?> databaseContainer, String sql) throws SQLException {
    try (Connection connection = DriverManager.getConnection(databaseContainer.getJdbcUrl(),
        databaseContainer.getUsername(), databaseContainer.getPassword());
         Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private static String query(JdbcDatabaseContainer<?> databaseContainer, String databaseName, String sql)
      throws SQLException {
    String url = "jdbc:postgresql://" + databaseContainer.getHost() + ":"
        + databaseContainer.getMappedPort(5432) + "/" + databaseName;
    try (Connection connection = DriverManager.getConnection(url,
        databaseContainer.getUsername(), databaseContainer.getPassword());
         Statement statement = connection.createStatement();
         ResultSet resultSet = statement.executeQuery(sql)) {
      resultSet.next();
      return resultSet.getString(1);
    }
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
