package io.github.liquibaseui.engine.liquibase.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.SchemaToolsService;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.jdbc.PostgresqlEngineAdapter;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import io.github.liquibaseui.engine.tunnel.JschSshTunnelGateway;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;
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
 * Real PostgreSQL: diff and generate-changelog open project connections through the connection
 * runtime (vault credential, driver from the drivers folder via {@code Driver.connect()}), not by
 * URL; a locked vault is a typed error.
 */
@Testcontainers(disabledWithoutDocker = true)
class LiquibaseSchemaToolsAdapterContainersTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  @TempDir
  Path projectRoot;

  @TempDir
  Path drivers;

  private final Map<ConnectionId, ConnectionDescriptorLookup.ResolvedConnection> open = new HashMap<>();
  private final Map<CredentialId, String> secrets = new HashMap<>();
  private boolean vaultUnlocked = true;
  private SchemaToolsService service;
  private ConnectionId reference;
  private ConnectionId target;
  private String referenceDatabase;

  @BeforeEach
  void twoDatabases() throws Exception {
    Files.copy(Path.of(org.postgresql.Driver.class.getProtectionDomain().getCodeSource().getLocation().toURI()),
        drivers.resolve("postgresql.jar"));
    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactId driverId = registry.scan(drivers, null).drivers().getFirst().id();
    referenceDatabase = createDatabase();
    reference = register("orders@staging", referenceDatabase, driverId);
    target = register("orders@prod", createDatabase(), driverId);
    LiquibaseConnectionRuntime runtime = new LiquibaseConnectionRuntime(
        id -> Optional.ofNullable(open.get(id)), new MapSecretStore(), registry,
        List.of(new PostgresqlEngineAdapter()), new JschSshTunnelGateway(), new ConnectionFailureClassifier());
    service = new SchemaToolsService(new LiquibaseSchemaToolsAdapter(runtime));
  }

  @Test
  void diff_whenReferenceHasAnExtraTable_reportsIt() throws Exception {
    execute(referenceDatabase, "CREATE TABLE orders (id BIGINT PRIMARY KEY)");

    SchemaToolsPort.SchemaDiffResult result = service.diff(new SchemaToolsPort.SchemaDiffRequest(reference, target, null));

    assertThat(result.hasDifferences()).isTrue();
    assertThat(String.join("\n", result.lines()).toLowerCase()).contains("orders");
  }

  @Test
  void diff_whenSchemasMatch_reportsNoDifferences() {
    SchemaToolsPort.SchemaDiffResult result = service.diff(new SchemaToolsPort.SchemaDiffRequest(reference, target, "public"));

    assertThat(result.hasDifferences()).as(String.join("\n", result.lines())).isFalse();
  }

  @Test
  void generateChangelog_writesTheSourceSchemaInsideTheProject() throws Exception {
    execute(referenceDatabase, "CREATE TABLE customers (id BIGINT PRIMARY KEY)");
    SchemaToolsPort.GenerateChangelogRequest request = new SchemaToolsPort.GenerateChangelogRequest(
        reference, projectRoot, Path.of("db/generated/changelog.yaml"));

    assertThat(service.planGenerateChangelog(request).overwritesExisting()).isFalse();
    SchemaToolsPort.GenerateChangelogResult result = service.generateChangelog(request, false);

    Path written = projectRoot.toRealPath().resolve("db/generated/changelog.yaml");
    assertThat(result.outputPath()).isEqualTo(written);
    assertThat(Files.readString(written)).contains("databaseChangeLog").contains("customers");
  }

  @Test
  void lockedVault_isATypedError_andNothingIsWritten() {
    vaultUnlocked = false;
    SchemaToolsPort.GenerateChangelogRequest request = new SchemaToolsPort.GenerateChangelogRequest(
        reference, projectRoot, Path.of("changelog.yaml"));

    assertThatThrownBy(() -> service.generateChangelog(request, false))
        .isInstanceOfSatisfying(CoreException.class, error -> assertThat(error.getCode()).isEqualTo(ErrorCode.VAULT_LOCKED));
    assertThat(projectRoot.resolve("changelog.yaml")).doesNotExist();
  }

  private ConnectionId register(String name, String database, ArtifactId driverId) {
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(), name, EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(postgres.getHost(), postgres.getMappedPort(5432), database, null),
        postgres.getUsername(), CredentialId.random(), driverId);
    open.put(connection.id(), new ConnectionDescriptorLookup.ResolvedConnection(
        projectRoot, connection, new ChangelogRoots(Path.of("db/changelog.yaml"), null)));
    secrets.put(connection.credentialRef(), postgres.getPassword());
    return connection.id();
  }

  private static String createDatabase() throws Exception {
    String name = "lbui_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    try (Connection admin = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
         Statement statement = admin.createStatement()) {
      statement.execute("CREATE DATABASE " + name);
    }
    return name;
  }

  private static void execute(String database, String sql) throws Exception {
    String url = postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + database);
    try (Connection connection = DriverManager.getConnection(url, postgres.getUsername(), postgres.getPassword());
         Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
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
      return vaultUnlocked;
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
