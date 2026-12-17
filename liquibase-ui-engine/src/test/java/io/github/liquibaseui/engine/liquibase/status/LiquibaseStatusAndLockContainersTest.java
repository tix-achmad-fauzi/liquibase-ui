package io.github.liquibaseui.engine.liquibase.status;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.LockService;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.StatusService;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.jdbc.PostgresqlEngineAdapter;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseCommandRunner;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseUpdateExecutor;
import io.github.liquibaseui.engine.liquibase.execution.UpdateSqlMigrationEngine;
import io.github.liquibaseui.engine.liquibase.locks.LiquibaseLockAdapter;
import io.github.liquibaseui.engine.liquibase.preview.LiquibasePreviewSqlGenerator;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import io.github.liquibaseui.engine.tunnel.JschSshTunnelGateway;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Real PostgreSQL: status/history through Liquibase match what update applied and use the same
 * keys as the changelog inspector; lock inspection and release work for DDL and DML lock tables,
 * also through a RELEASE_LOCK plan and with a broken changelog. Each test uses a fresh database.
 */
@Testcontainers(disabledWithoutDocker = true)
class LiquibaseStatusAndLockContainersTest {

  private static final String DDL_CHANGELOG = """
      databaseChangeLog:
        - changeSet:
            id: 0-raw-sql
            author: lbui
            changes:
              - sql:
                  sql: CREATE TABLE audit_note (id INT)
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
  private static final String DML_CHANGELOG = """
      databaseChangeLog:
        - changeSet:
            id: dml-1
            author: lbui
            changes:
              - insert:
                  tableName: customer
                  columns:
                    - column: {name: id, valueNumeric: 1}
      """;
  private static final ChangelogRoots ROOTS = new ChangelogRoots(Path.of("db/changelog.yaml"), Path.of("db/dml.yaml"));

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  @TempDir
  Path projectRoot;

  @TempDir
  Path drivers;

  private final Map<ConnectionId, ConnectionDescriptorLookup.ResolvedConnection> open = new HashMap<>();
  private final Map<CredentialId, String> secrets = new HashMap<>();
  private String databaseName;
  private ConnectionId connectionId;
  private LiquibaseStatusSuppliers suppliers;
  private StatusService statusService;
  private LockService lockService;
  private UpdateSqlMigrationEngine engine;
  private OperationPlanner planner;

  @BeforeEach
  void setUp() throws Exception {
    Files.createDirectories(projectRoot.resolve("db"));
    Files.writeString(projectRoot.resolve("db/changelog.yaml"), DDL_CHANGELOG);
    Files.writeString(projectRoot.resolve("db/dml.yaml"), DML_CHANGELOG);
    Files.copy(Path.of(org.postgresql.Driver.class.getProtectionDomain().getCodeSource().getLocation().toURI()),
        drivers.resolve("postgresql.jar"));
    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactId driverId = registry.scan(drivers, null).drivers().getFirst().id();
    databaseName = "lbui_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    try (Connection admin = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
         Statement statement = admin.createStatement()) {
      statement.execute("CREATE DATABASE " + databaseName);
    }

    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(), "pg", EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(postgres.getHost(), postgres.getMappedPort(5432), databaseName, null),
        postgres.getUsername(), CredentialId.random(), driverId);
    connectionId = connection.id();
    open.put(connectionId, new ConnectionDescriptorLookup.ResolvedConnection(projectRoot, connection, ROOTS));
    secrets.put(connection.credentialRef(), postgres.getPassword());

    LiquibaseCommandRunner runner = new LiquibaseCommandRunner(new LiquibaseConnectionRuntime(
        id -> Optional.ofNullable(open.get(id)), new MapSecretStore(), registry,
        List.of(new PostgresqlEngineAdapter()), new JschSshTunnelGateway(), new ConnectionFailureClassifier()));
    suppliers = new LiquibaseStatusSuppliers(runner);
    statusService = new StatusService(new LiquibaseDatabaseStateReader(
        id -> suppliers.status(id, ChangelogRoots.DDL_TRACKING_TABLE),
        id -> suppliers.history(id, ChangelogRoots.DDL_TRACKING_TABLE),
        suppliers::status,
        suppliers::history));
    LiquibaseLockAdapter locks = new LiquibaseLockAdapter(runner);
    lockService = new LockService(locks, locks);
    LiquibaseUpdateExecutor executor = new LiquibaseUpdateExecutor(runner, locks);
    ClockPort clock = Instant::now;
    engine = new UpdateSqlMigrationEngine(new LiquibasePreviewSqlGenerator(runner), executor, executor, clock);
    planner = new OperationPlanner(engine, clock);
  }

  @Test
  void status_beforeAnyUpdate_isAllPendingAndCreatesNothing() throws Exception {
    List<ChangesetStatus> status = statusService.status(connectionId);

    assertThat(status).extracting(ChangesetStatus::state).containsOnly(ChangesetState.PENDING);
    assertThat(status).extracting(value -> value.key().id()).containsExactly("0-raw-sql", "1-customer", "2-orders");
    assertThat(tableExists("databasechangelog")).isFalse();
    assertThat(tableExists("databasechangeloglock")).isFalse();
  }

  @Test
  void status_afterPartialUpdate_pendingAndAppliedMatchAndKeysMatchInspector() throws Exception {
    engine.execute(promotionPlan(2));

    List<NormalizedChangeset> changelog = new LiquibaseChangelogInspector()
        .inspect(connectionId, projectRoot, ROOTS.ddlRoot());
    List<ChangesetStatus> applied = statusService.applied(connectionId);
    List<ChangesetStatus> pending = statusService.pending(connectionId);

    assertThat(applied).extracting(ChangesetStatus::key).containsExactly(changelog.get(0).key(), changelog.get(1).key());
    assertThat(applied).extracting(ChangesetStatus::checksum)
        .containsExactly(changelog.get(0).checksum(), changelog.get(1).checksum());
    assertThat(pending).extracting(ChangesetStatus::key).containsExactly(changelog.get(2).key());
    assertThat(pending.getFirst().checksum()).isEqualTo(changelog.get(2).checksum());
    assertThat(changelog.get(0).key().path().toString().replace('\\', '/')).isEqualTo("db/changelog.yaml");
  }

  @Test
  void history_afterFullUpdate_isNewestFirstAndLimited() {
    engine.execute(planner.planUpdate(connectionId));

    List<HistoryEntry> history = statusService.history(connectionId, 10);

    assertThat(statusService.pending(connectionId)).isEmpty();
    assertThat(history).extracting(entry -> entry.key().id()).containsExactly("2-orders", "1-customer", "0-raw-sql");
    assertThat(history).allSatisfy(entry -> {
      assertThat(entry.executedAt()).isNotNull();
      assertThat(entry.deploymentId()).isNotBlank();
      assertThat(entry.checksum()).isNotNull();
    });
    assertThat(statusService.history(connectionId, 1)).hasSize(1);
  }

  @Test
  void dmlStatus_usesDmlTrackingTableAndChangelog() {
    engine.execute(planner.planUpdate(connectionId));
    assertThat(suppliers.status(connectionId, ChangelogRoots.DML_TRACKING_TABLE))
        .singleElement().satisfies(status -> assertThat(status.state()).isEqualTo(ChangesetState.PENDING));
    OperationPlan provisional = new OperationPlan(OperationId.random(), connectionId, OperationType.DML_UPDATE,
        "-- pending --", Instant.now());

    engine.execute(planner.planDmlUpdate(connectionId, engine.preview(provisional)));

    assertThat(suppliers.status(connectionId, ChangelogRoots.DML_TRACKING_TABLE))
        .singleElement().satisfies(status -> assertThat(status.state()).isEqualTo(ChangesetState.DEPLOYED));
    assertThat(statusService.applied(connectionId)).hasSize(3);
  }

  @Test
  void lock_whenHeld_isInspectedAndReleased() throws Exception {
    assertThat(lockService.inspect(connectionId).locked()).isFalse();
    assertThat(tableExists("databasechangeloglock")).as("inspection creates nothing").isFalse();
    engine.execute(planner.planUpdate(connectionId));
    holdLock("databasechangeloglock", "ci-runner (10.0.0.7)");

    LockService.LockInfo held = lockService.inspect(connectionId);
    lockService.release(connectionId, false, false);

    assertThat(held.locked()).isTrue();
    assertThat(held.lockedBy()).isEqualTo("ci-runner (10.0.0.7)");
    assertThat(held.lockedAt()).isNotNull();
    assertThat(lockService.inspect(connectionId).locked()).isFalse();
  }

  @Test
  void dmlLock_whenHeld_isInspectedAndReleased() throws Exception {
    engine.execute(planner.planUpdate(connectionId));
    OperationPlan provisional = new OperationPlan(OperationId.random(), connectionId, OperationType.DML_UPDATE,
        "-- pending --", Instant.now());
    engine.execute(planner.planDmlUpdate(connectionId, engine.preview(provisional)));
    holdLock("databasechangeloglock_dml", "dml-runner");

    assertThat(lockService.inspect(connectionId).lockedBy()).isEqualTo("dml-runner");
    lockService.release(connectionId, false, false);

    assertThat(lockService.inspect(connectionId).locked()).isFalse();
  }

  @Test
  void releaseLockPlan_releasesThroughLockAdapterEvenWithBrokenChangelog() throws Exception {
    engine.execute(planner.planUpdate(connectionId));
    holdLock("databasechangeloglock", "crashed-deploy");
    Files.writeString(projectRoot.resolve("db/changelog.yaml"), "databaseChangeLog: [ this is not valid");

    engine.execute(planner.planReleaseLock(connectionId, Instant.now(), false));

    assertThat(lockService.inspect(connectionId).locked()).isFalse();
  }

  private OperationPlan promotionPlan(int eligible) {
    return new OperationPlan(OperationId.random(), connectionId, OperationType.DDL_PROMOTION, "-- pending --",
        Instant.now()).withEligibleChangesetCount(eligible);
  }

  /** Test-side simulation of a crashed deployment that left the changelog lock held. */
  private void holdLock(String lockTable, String lockedBy) throws SQLException {
    try (Connection connection = target(); Statement statement = connection.createStatement()) {
      statement.executeUpdate("UPDATE " + lockTable + " SET locked = TRUE, lockgranted = NOW(), lockedby = '"
          + lockedBy + "' WHERE id = 1");
    }
  }

  private boolean tableExists(String table) throws SQLException {
    try (Connection connection = target(); Statement statement = connection.createStatement();
         ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM information_schema.tables "
             + "WHERE table_schema = 'public' AND table_name = '" + table + "'")) {
      result.next();
      return result.getInt(1) > 0;
    }
  }

  private Connection target() throws SQLException {
    return DriverManager.getConnection(postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + databaseName),
        postgres.getUsername(), postgres.getPassword());
  }

  private final class MapSecretStore implements SecretStore {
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
      secrets.put(credentialId, new String(secret));
    }

    @Override
    public Optional<char[]> get(CredentialId credentialId) {
      return Optional.ofNullable(secrets.get(credentialId)).map(String::toCharArray);
    }

    @Override
    public void delete(CredentialId credentialId) {
      secrets.remove(credentialId);
    }
  }
}
