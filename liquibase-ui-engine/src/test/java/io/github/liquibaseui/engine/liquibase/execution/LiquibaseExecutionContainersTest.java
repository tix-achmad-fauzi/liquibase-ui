package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.jdbc.PostgresqlEngineAdapter;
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
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Real Liquibase against PostgreSQL through the connection runtime: preview never mutates, update
 * and update-count are recorded by Liquibase, DML uses its own tracking tables, and rollbacks run
 * for exactly the planned target. Each test uses a fresh database.
 */
@Testcontainers(disabledWithoutDocker = true)
class LiquibaseExecutionContainersTest {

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
        - changeSet:
            id: dml-2
            author: lbui
            changes:
              - insert:
                  tableName: customer
                  columns:
                    - column: {name: id, valueNumeric: 2}
        - changeSet:
            id: dml-3
            author: lbui
            changes:
              - insert:
                  tableName: customer
                  columns:
                    - column: {name: id, valueNumeric: 3}
      """;

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  @TempDir
  Path projectRoot;

  @TempDir
  Path drivers;

  private final Map<ConnectionId, ConnectionDescriptorLookup.ResolvedConnection> open = new HashMap<>();
  private final InMemorySecretStore secretStore = new InMemorySecretStore();
  private ArtifactId driverId;
  private String databaseName;
  private LiquibasePreviewSqlGenerator previewGenerator;
  private LiquibaseUpdateExecutor executor;
  private UpdateSqlMigrationEngine engine;
  private OperationPlanner planner;
  private RollbackService rollbackService;

  @BeforeEach
  void setUp() throws Exception {
    Files.createDirectories(projectRoot.resolve("db"));
    Files.writeString(projectRoot.resolve("db/changelog.yaml"), DDL_CHANGELOG);
    Files.writeString(projectRoot.resolve("db/dml.yaml"), DML_CHANGELOG);
    Files.copy(Path.of(org.postgresql.Driver.class.getProtectionDomain().getCodeSource().getLocation().toURI()),
        drivers.resolve("postgresql.jar"));
    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    driverId = registry.scan(drivers, null).drivers().getFirst().id();

    databaseName = "lbui_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    try (Connection admin = admin(); Statement statement = admin.createStatement()) {
      statement.execute("CREATE DATABASE " + databaseName);
    }

    LiquibaseConnectionRuntime runtime = new LiquibaseConnectionRuntime(
        id -> Optional.ofNullable(open.get(id)),
        secretStore,
        registry,
        List.of(new PostgresqlEngineAdapter()),
        new JschSshTunnelGateway(),
        new ConnectionFailureClassifier()
    );
    LiquibaseCommandRunner runner = new LiquibaseCommandRunner(runtime);
    ClockPort clock = Instant::now;
    previewGenerator = new LiquibasePreviewSqlGenerator(runner);
    executor = new LiquibaseUpdateExecutor(runner);
    engine = new UpdateSqlMigrationEngine(previewGenerator, executor, executor, clock);
    planner = new OperationPlanner(engine, clock);
    LiquibaseRollbackAdapter rollbackAdapter = new LiquibaseRollbackAdapter(runner);
    rollbackService = new RollbackService(planner, rollbackAdapter, rollbackAdapter);
  }

  @Test
  void preview_returnsUpdateSqlWithoutChangingTheDatabase() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), null));

    String sql = previewGenerator.generateUpdateSql(id);

    assertThat(sql).containsIgnoringCase("CREATE TABLE").contains("customer").contains("orders");
    assertThat(tableExists("customer")).isFalse();
    assertThat(trackedChangesets("databasechangelog")).isZero();
  }

  @Test
  void execute_update_appliesChangesetsAndLiquibaseRecordsThemWithRelativeFileName() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), null));
    OperationPlan plan = planner.planUpdate(id);

    assertThat(engine.execute(plan).success()).isTrue();

    assertThat(tableExists("customer")).isTrue();
    assertThat(tableExists("orders")).isTrue();
    assertThat(trackedChangesets("databasechangelog")).isEqualTo(3);
    assertThat(query("SELECT DISTINCT filename FROM databasechangelog")).isEqualTo("db/changelog.yaml");
  }

  @Test
  void promotion_previewsAndAppliesExactlyTheEligibleCountThenTags() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), null));
    OperationPlan plan = promotionPlan(id, 2);

    String preview = engine.preview(plan);
    engine.execute(plan);

    assertThat(preview).contains("audit_note").contains("customer").doesNotContain("orders");
    assertThat(trackedChangesets("databasechangelog")).isEqualTo(2);
    assertThat(tableExists("orders")).isFalse();
    assertThat(query("SELECT tag FROM databasechangelog WHERE id = '1-customer'")).startsWith("liquibase-ui/");
  }

  @Test
  void dmlUpdate_usesDmlTrackingTablesOnly() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), Path.of("db/dml.yaml")));
    engine.execute(planner.planUpdate(id));
    OperationPlan provisional = new OperationPlan(OperationId.random(), id, OperationType.DML_UPDATE, "-- pending --",
        Instant.now());
    OperationPlan dml = planner.planDmlUpdate(id, engine.preview(provisional));

    assertThat(dml.previewSql()).containsIgnoringCase("INSERT INTO").contains("customer");
    engine.execute(dml);

    assertThat(trackedChangesets("databasechangelog_dml")).isEqualTo(3);
    assertThat(trackedChangesets("databasechangelog")).isEqualTo(3);
    assertThat(query("SELECT COUNT(*) FROM customer")).isEqualTo("3");
  }

  @Test
  void dmlUpdateWithCount_previewsAndAppliesOnlyTheNextPendingDataFixes() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), Path.of("db/dml.yaml")));
    engine.execute(planner.planUpdate(id));

    OperationPlan first = planner.planDmlUpdate(id, 1);
    assertThat(first.previewSql()).contains("VALUES (1)").doesNotContain("VALUES (2)").doesNotContain("VALUES (3)");
    assertThat(trackedChangesets("databasechangelog_dml")).as("preview does not apply").isZero();
    engine.execute(first);

    assertThat(query("SELECT string_agg(id::text, ',' ORDER BY id) FROM customer")).isEqualTo("1");
    assertThat(query("SELECT id FROM databasechangelog_dml")).isEqualTo("dml-1");

    OperationPlan next = planner.planDmlUpdate(id, 1);
    assertThat(next.previewSql()).contains("VALUES (2)").doesNotContain("VALUES (3)");
    engine.execute(next);

    assertThat(query("SELECT string_agg(id::text, ',' ORDER BY id) FROM customer")).isEqualTo("1,2");
    assertThat(trackedChangesets("databasechangelog_dml")).isEqualTo(2);
    assertThat(trackedChangesets("databasechangelog")).isEqualTo(3);
  }

  @Test
  void rollbackByCount_previewsAndRollsBackOnlyThePlannedChangesets() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), null));
    engine.execute(planner.planUpdate(id));

    OperationPlan rollback = rollbackService.planByCount(id, 1);
    engine.execute(rollback);

    assertThat(rollback.eligibleChangesetCount()).isEqualTo(1);
    assertThat(rollback.previewSql()).containsIgnoringCase("DROP TABLE").contains("orders").doesNotContain("customer");
    assertThat(tableExists("orders")).isFalse();
    assertThat(tableExists("customer")).isTrue();
    assertThat(trackedChangesets("databasechangelog")).isEqualTo(2);
  }

  @Test
  void rollbackByTag_rollsBackChangesetsAppliedAfterThePromotionTag() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), null));
    engine.execute(promotionPlan(id, 2));
    String tag = query("SELECT tag FROM databasechangelog WHERE id = '1-customer'");
    engine.execute(planner.planUpdate(id));

    OperationPlan rollback = rollbackService.planByTag(id, tag);
    engine.execute(rollback);

    assertThat(rollback.eligibleChangesetCount()).isEqualTo(1);
    assertThat(tableExists("orders")).isFalse();
    assertThat(tableExists("customer")).isTrue();
  }

  @Test
  void rollback_whenCoveringChangesetWithoutRollback_isRefusedAtPlanning() throws Exception {
    ConnectionId id = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), null));
    engine.execute(planner.planUpdate(id));

    assertCode(() -> rollbackService.planByCount(id, 3), ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS);
    assertCode(() -> rollbackService.planByDate(id, Instant.parse("2000-01-01T00:00:00Z")),
        ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS);
    assertThat(trackedChangesets("databasechangelog")).isEqualTo(3);
  }

  @Test
  void changelogLocation_isContainedAndValidated() {
    ConnectionId outside = connection(new ChangelogRoots(Path.of("../outside.yaml"), null));
    ConnectionId missing = connection(new ChangelogRoots(Path.of("db/missing.yaml"), null));
    ConnectionId noDml = connection(new ChangelogRoots(Path.of("db/changelog.yaml"), null));
    OperationType dml = OperationType.DML_UPDATE;

    assertCode(() -> previewGenerator.generateUpdateSql(outside), ErrorCode.PATH_OUTSIDE_ROOT);
    assertCode(() -> previewGenerator.generateUpdateSql(missing), ErrorCode.CHANGELOG_INVALID);
    assertCode(() -> previewGenerator.generateUpdateSql(noDml, dml, dml.trackingTable(), dml.lockTable()),
        ErrorCode.VALIDATION_FAILED);
  }

  private OperationPlan promotionPlan(ConnectionId id, int eligible) {
    return new OperationPlan(OperationId.random(), id, OperationType.DDL_PROMOTION, "-- pending --", Instant.now())
        .withEligibleChangesetCount(eligible);
  }

  private ConnectionId connection(ChangelogRoots changelogs) {
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(), "pg", EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(postgres.getHost(), postgres.getMappedPort(5432), databaseName, null),
        postgres.getUsername(), CredentialId.random(), driverId);
    open.put(connection.id(), new ConnectionDescriptorLookup.ResolvedConnection(projectRoot, connection, changelogs));
    secretStore.put(connection.credentialRef(), postgres.getPassword().toCharArray());
    return connection.id();
  }

  private boolean tableExists(String table) throws SQLException {
    return !"0".equals(query(
        "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name = '" + table + "'"));
  }

  private int trackedChangesets(String trackingTable) throws SQLException {
    return tableExists(trackingTable) ? Integer.parseInt(query("SELECT COUNT(*) FROM " + trackingTable)) : 0;
  }

  /** Test-side read-only verification of what Liquibase wrote. */
  private String query(String sql) throws SQLException {
    try (Connection connection = DriverManager.getConnection(
        postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + databaseName),
        postgres.getUsername(), postgres.getPassword());
         Statement statement = connection.createStatement();
         ResultSet result = statement.executeQuery(sql)) {
      return result.next() ? result.getString(1) : null;
    }
  }

  private static Connection admin() throws SQLException {
    return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
  }

  private static void assertCode(ThrowingCallable call, ErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(code));
  }

  private static final class InMemorySecretStore implements SecretStore {
    private final Map<CredentialId, String> secrets = new HashMap<>();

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
