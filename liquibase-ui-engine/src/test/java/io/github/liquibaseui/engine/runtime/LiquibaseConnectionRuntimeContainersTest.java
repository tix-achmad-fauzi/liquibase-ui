package io.github.liquibaseui.engine.runtime;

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
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.jdbc.PostgresqlEngineAdapter;
import io.github.liquibaseui.engine.tunnel.JschSshTunnelGateway;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import liquibase.database.core.PostgresDatabase;
import liquibase.database.jvm.JdbcConnection;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real PostgreSQL, driver loaded from a JAR in a drivers directory through the isolated loader. */
@Testcontainers(disabledWithoutDocker = true)
class LiquibaseConnectionRuntimeContainersTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  @TempDir
  Path tempDir;

  private final Map<ConnectionId, DatabaseConnection> openConnections = new HashMap<>();
  private final InMemorySecretStore secretStore = new InMemorySecretStore();
  private ArtifactId driverId;
  private LiquibaseConnectionRuntime runtime;

  @BeforeEach
  void setUp() throws Exception {
    Path drivers = Files.createDirectories(tempDir.resolve("drivers"));
    Path driverJar = Path.of(org.postgresql.Driver.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Files.copy(driverJar, drivers.resolve("postgresql.jar"));
    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactRegistry.RegistrySnapshot snapshot = registry.scan(drivers, tempDir.resolve("extensions"));
    driverId = snapshot.drivers().getFirst().id();
    assertThat(snapshot.drivers().getFirst().valid()).isTrue();

    ConnectionDescriptorLookup lookup = id -> Optional.ofNullable(openConnections.get(id))
        .map(connection -> new ConnectionDescriptorLookup.ResolvedConnection(
            tempDir, connection, new ChangelogRoots(Path.of("db/changelog.yaml"), null)));
    runtime = new LiquibaseConnectionRuntime(
        lookup,
        secretStore,
        registry,
        List.of(new PostgresqlEngineAdapter()),
        new JschSshTunnelGateway(),
        new ConnectionFailureClassifier()
    );
  }

  @Test
  void withDatabase_opensPostgresThroughIsolatedDriverAndClosesIt() {
    DatabaseConnection connection = open(postgres.getDatabaseName(), postgres.getPassword());
    AtomicReference<Connection> underlying = new AtomicReference<>();

    Integer selected = runtime.withDatabase(connection.id(), open -> {
      assertThat(open.database()).isInstanceOf(PostgresDatabase.class);
      Connection jdbc = ((JdbcConnection) open.database().getConnection()).getUnderlyingConnection();
      underlying.set(jdbc);
      assertThat(jdbc.getClass().getClassLoader())
          .as("driver classes come from the drivers directory, not the application class path")
          .isNotSameAs(org.postgresql.Driver.class.getClassLoader());
      try (Statement statement = jdbc.createStatement(); ResultSet result = statement.executeQuery("SELECT 1")) {
        result.next();
        return result.getInt(1);
      }
    });

    assertThat(selected).isEqualTo(1);
    assertThat(underlying.get()).satisfies(jdbc -> assertThat(jdbc.isClosed()).isTrue());
  }

  @Test
  void withDatabase_whenPasswordWrong_failsWithAuthenticationFailed() {
    DatabaseConnection connection = open(postgres.getDatabaseName(), "not-the-password");

    assertCode(() -> runtime.withDatabase(connection.id(), open -> null), ErrorCode.AUTHENTICATION_FAILED);
  }

  @Test
  void withDatabase_whenDatabaseMissing_failsWithDatabaseNotFound() {
    DatabaseConnection connection = open("no_such_database", postgres.getPassword());

    assertCode(() -> runtime.withDatabase(connection.id(), open -> null), ErrorCode.DATABASE_NOT_FOUND);
  }

  @Test
  void withDatabase_whenVaultLocked_failsWithVaultLocked() {
    DatabaseConnection connection = open(postgres.getDatabaseName(), postgres.getPassword());
    secretStore.lock();

    assertCode(() -> runtime.withDatabase(connection.id(), open -> null), ErrorCode.VAULT_LOCKED);
  }

  private DatabaseConnection open(String database, String password) {
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(), "pg", EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(postgres.getHost(), postgres.getMappedPort(5432), database, null),
        postgres.getUsername(), CredentialId.random(), driverId);
    openConnections.put(connection.id(), connection);
    secretStore.put(connection.credentialRef(), password.toCharArray());
    return connection;
  }

  private static void assertCode(ThrowingCallable call, ErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(code));
  }

  private static final class InMemorySecretStore implements SecretStore {
    private final Map<CredentialId, String> secrets = new HashMap<>();
    private boolean unlocked = true;

    @Override
    public void unlock(char[] masterPassword, Duration inactivityTimeout) {
      unlocked = true;
    }

    @Override
    public void lock() {
      unlocked = false;
    }

    @Override
    public boolean isUnlocked() {
      return unlocked;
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
