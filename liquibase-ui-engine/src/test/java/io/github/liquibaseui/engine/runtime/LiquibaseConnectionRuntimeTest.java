package io.github.liquibaseui.engine.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ArtifactBundleRef;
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
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.jdbc.PostgresqlEngineAdapter;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import liquibase.Scope;
import liquibase.database.core.MockDatabase;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LiquibaseConnectionRuntimeTest {

  private static final Path PROJECT_ROOT = Path.of("/workspace/demo");
  private static final ChangelogRoots CHANGELOGS = new ChangelogRoots(Path.of("db/changelog.yaml"), null);
  private static final String PASSWORD = "s3cret-value";
  private static final ArtifactId DRIVER_ID = new ArtifactId("sha-pg", "org.postgresql:postgresql:42.7.3");

  private FakeLookup lookup;
  private FakeSecretStore secretStore;
  private FakeArtifactRegistry artifactRegistry;
  private FakeTunnelGateway tunnelGateway;
  private LiquibaseConnectionRuntime runtime;
  private ClassLoader originalContextLoader;

  @BeforeEach
  void setUp() {
    RecordingDriver.reset();
    lookup = new FakeLookup();
    secretStore = new FakeSecretStore();
    artifactRegistry = new FakeArtifactRegistry();
    tunnelGateway = new FakeTunnelGateway();
    runtime = new LiquibaseConnectionRuntime(
        lookup,
        secretStore,
        artifactRegistry,
        List.of(new PostgresqlEngineAdapter()),
        tunnelGateway,
        new ConnectionFailureClassifier(),
        connection -> new MockDatabase()
    );
    originalContextLoader = Thread.currentThread().getContextClassLoader();
  }

  @AfterEach
  void restoreContextLoader() {
    Thread.currentThread().setContextClassLoader(originalContextLoader);
  }

  @Test
  void withDatabase_opensRunsAndClosesWithIsolatedContextLoader() {
    DatabaseConnection connection = open(postgres(null, null));
    AtomicReference<ClassLoader> contextLoaderDuringWork = new AtomicReference<>();
    AtomicReference<ClassLoader> liquibaseLoaderDuringWork = new AtomicReference<>();

    String result = runtime.withDatabase(connection.id(), database -> {
      contextLoaderDuringWork.set(Thread.currentThread().getContextClassLoader());
      liquibaseLoaderDuringWork.set(Scope.getCurrentScope().getClassLoader());
      assertThat(database.projectRoot()).isEqualTo(PROJECT_ROOT);
      assertThat(database.connection()).isEqualTo(connection);
      assertThat(database.changelogs()).isEqualTo(CHANGELOGS);
      assertThat(database.database()).isInstanceOf(MockDatabase.class);
      return "done";
    });

    assertThat(result).isEqualTo("done");
    assertThat(RecordingDriver.url.get()).isEqualTo("jdbc:postgresql://db.internal:5432/app");
    assertThat(RecordingDriver.user.get()).isEqualTo("app_user");
    assertThat(RecordingDriver.password.get()).isEqualTo(PASSWORD);
    assertThat(contextLoaderDuringWork.get()).isSameAs(artifactRegistry.runtimeLoader);
    assertThat(liquibaseLoaderDuringWork.get()).isSameAs(Scope.class.getClassLoader());
    assertThat(Thread.currentThread().getContextClassLoader()).isSameAs(originalContextLoader);
    assertThat(RecordingDriver.connectionClosed.get()).isTrue();
    assertThat(artifactRegistry.runtimeClosed.get()).isTrue();
    assertThat(secretStore.handedOut).singleElement().satisfies(secret -> assertThat(secret).containsOnly('\0'));
  }

  @Test
  void withDatabase_opensAndClosesLiquibaseDatabaseInsideLiquibaseClassLoaderScope() {
    DatabaseConnection connection = open(postgres(null, null));
    AtomicReference<ClassLoader> openerLoader = new AtomicReference<>();
    AtomicReference<ClassLoader> closeLoader = new AtomicReference<>();
    LiquibaseConnectionRuntime scopedRuntime = new LiquibaseConnectionRuntime(
        lookup, secretStore, artifactRegistry, List.of(new PostgresqlEngineAdapter()), tunnelGateway,
        new ConnectionFailureClassifier(),
        jdbc -> {
          openerLoader.set(Scope.getCurrentScope().getClassLoader());
          return new MockDatabase() {
            @Override
            public void close() {
              closeLoader.set(Scope.getCurrentScope().getClassLoader());
            }
          };
        });

    scopedRuntime.withDatabase(connection.id(), database -> null);

    assertThat(openerLoader.get())
        .as("Liquibase factories must never be built with the isolated driver loader")
        .isSameAs(Scope.class.getClassLoader());
    assertThat(closeLoader.get()).isSameAs(Scope.class.getClassLoader());
  }

  @Test
  void withDatabase_whenConnectionNotOpen_failsWithValidationFailed() {
    assertCode(() -> runtime.withDatabase(ConnectionId.random(), database -> null), ErrorCode.VALIDATION_FAILED)
        .hasMessage(LiquibaseConnectionRuntime.NOT_OPEN_MESSAGE);
    assertThat(artifactRegistry.acquired.get()).isFalse();
  }

  @Test
  void withDatabase_whenVaultLocked_failsWithVaultLockedBeforeLoadingDriver() {
    DatabaseConnection connection = open(postgres(null, null));
    secretStore.unlocked = false;

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.VAULT_LOCKED);
    assertThat(artifactRegistry.acquired.get()).isFalse();
    assertThat(RecordingDriver.url.get()).isNull();
  }

  @Test
  void withDatabase_whenVaultLocksWhileReading_failsWithVaultLocked() {
    DatabaseConnection connection = open(postgres(null, null));
    secretStore.lockOnGet = true;

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.VAULT_LOCKED);
  }

  @Test
  void withDatabase_whenCredentialCannotBeDecrypted_failsWithVaultPasswordInvalid() {
    DatabaseConnection connection = open(postgres(null, null));
    secretStore.failDecrypt = true;

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.VAULT_PASSWORD_INVALID);
  }

  @Test
  void withDatabase_whenCredentialMissing_failsWithValidationFailed() {
    DatabaseConnection connection = open(postgres(null, null));
    secretStore.secrets.clear();

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.VALIDATION_FAILED)
        .hasMessageContaining("No credential");
  }

  @Test
  void withDatabase_whenDriverArtifactMissing_failsWithDriverMissing() {
    DatabaseConnection connection = open(postgres(null, null));
    artifactRegistry.descriptor = null;

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.DRIVER_MISSING);
  }

  @Test
  void withDatabase_whenEngineHasNoJdbcRuntime_failsWithValidationFailed() {
    DatabaseConnection mongo = new DatabaseConnection(
        ConnectionId.random(), "mongo", EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.MONGODB,
        ConnectionEndpoint.mongo("mongodb://db:27017", "app"), "app_user", CredentialId.random(),
        DRIVER_ID, new ArtifactBundleRef("sha-ext", List.of()));
    open(mongo);

    assertCode(() -> runtime.withDatabase(mongo.id(), database -> null), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void withDatabase_whenAuthenticationFails_classifiesClosesAndWipes() {
    DatabaseConnection connection = open(postgres(null, null));
    RecordingDriver.failure.set(new SQLException("FATAL: password authentication failed for user", "28P01"));

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.AUTHENTICATION_FAILED)
        .hasMessageContaining("28P01");
    assertThat(artifactRegistry.runtimeClosed.get()).isTrue();
    assertThat(Thread.currentThread().getContextClassLoader()).isSameAs(originalContextLoader);
    assertThat(secretStore.handedOut).singleElement().satisfies(secret -> assertThat(secret).containsOnly('\0'));
  }

  @Test
  void withDatabase_failureMessages_redactUrlUserInfoAndSecrets() {
    DatabaseConnection connection = open(postgres("jdbc:postgresql://app_user:topsecret@db.internal:5432/app", null));
    RecordingDriver.failure.set(new SQLException(
        "Connection to jdbc:postgresql://app_user:topsecret@db.internal:5432/app refused; password=topsecret", "08001"));

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.HOST_UNREACHABLE)
        .satisfies(failure -> assertThat(failure.getMessage()).doesNotContain("topsecret").contains("***"))
        .hasNoCause();
  }

  @Test
  void withDatabase_whenDriverRejectsUrl_failsWithDriverInvalid() {
    DatabaseConnection connection = open(postgres(null, null));
    RecordingDriver.returnNull.set(true);

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.DRIVER_INVALID);
  }

  @Test
  void withDatabase_withSshTunnel_connectsThroughLocalPortAndClosesTunnel() {
    DatabaseConnection.SshTunnelProfile profile =
        new DatabaseConnection.SshTunnelProfile("bastion", 22, "ops", null, "db.private", 5432, null);
    DatabaseConnection connection = open(postgres(null, profile));

    runtime.withDatabase(connection.id(), database -> {
      assertThat(tunnelGateway.closed.get()).isFalse();
      return null;
    });

    SshTunnelGateway.SshTunnelRequest request = tunnelGateway.request.get();
    assertThat(request.sshHost()).isEqualTo("bastion");
    assertThat(request.remoteHost()).isEqualTo("db.private");
    assertThat(request.remotePort()).isEqualTo(5432);
    assertThat(RecordingDriver.url.get()).isEqualTo("jdbc:postgresql://127.0.0.1:41000/app");
    assertThat(tunnelGateway.closed.get()).isTrue();
  }

  @Test
  void withDatabase_whenTunnelFails_failsWithHostUnreachable() {
    DatabaseConnection.SshTunnelProfile profile =
        new DatabaseConnection.SshTunnelProfile("bastion", 22, "ops", null, "db.private", 5432, null);
    DatabaseConnection connection = open(postgres(null, profile));
    tunnelGateway.fail = true;

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.HOST_UNREACHABLE)
        .hasMessageContaining("SSH tunnel");
    assertThat(artifactRegistry.runtimeClosed.get()).isTrue();
    assertThat(RecordingDriver.url.get()).isNull();
  }

  @Test
  void withDatabase_whenUrlOverrideCombinedWithTunnel_failsWithValidationFailed() {
    DatabaseConnection.SshTunnelProfile profile =
        new DatabaseConnection.SshTunnelProfile("bastion", 22, "ops", null, "db.private", 5432, null);
    DatabaseConnection connection = open(postgres("jdbc:postgresql://db.private:5432/app", profile));

    assertCode(() -> runtime.withDatabase(connection.id(), database -> null), ErrorCode.VALIDATION_FAILED);
    assertThat(tunnelGateway.request.get()).isNull();
  }

  @Test
  void withDatabase_whenWorkThrowsCoreException_propagatesItAndCloses() {
    DatabaseConnection connection = open(postgres(null, null));
    CoreException expected = new CoreException(ErrorCode.LOCKED, "busy");

    assertThatThrownBy(() -> runtime.withDatabase(connection.id(), database -> {
      throw expected;
    })).isSameAs(expected);
    assertThat(RecordingDriver.connectionClosed.get()).isTrue();
    assertThat(artifactRegistry.runtimeClosed.get()).isTrue();
  }

  @Test
  void withDatabase_whenWorkFailsWithSqlError_mapsToTypedError() {
    DatabaseConnection connection = open(postgres(null, null));

    assertCode(() -> runtime.withDatabase(connection.id(), database -> {
      throw new IllegalStateException("wrapped", new SQLException("relation \"x\" does not exist", "42P01"));
    }), ErrorCode.UNEXPECTED_ENGINE_ERROR).hasMessageContaining("42P01");
    assertThat(RecordingDriver.connectionClosed.get()).isTrue();
  }

  private DatabaseConnection open(DatabaseConnection connection) {
    lookup.connections.put(connection.id(), connection);
    secretStore.secrets.put(connection.credentialRef(), PASSWORD);
    return connection;
  }

  private static DatabaseConnection postgres(String urlOverride, DatabaseConnection.SshTunnelProfile tunnel) {
    return new DatabaseConnection(
        ConnectionId.random(), "demo-dev", EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint("db.internal", 5432, "app", urlOverride), "app_user", CredentialId.random(),
        DRIVER_ID, null, tunnel);
  }

  private static org.assertj.core.api.AbstractThrowableAssert<?, ? extends Throwable> assertCode(
      ThrowingCallable call,
      ErrorCode code
  ) {
    return assertThatThrownBy(call)
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(code));
  }

  private static final class FakeLookup implements ConnectionDescriptorLookup {
    private final Map<ConnectionId, DatabaseConnection> connections = new HashMap<>();

    @Override
    public Optional<ResolvedConnection> resolve(ConnectionId connectionId) {
      return Optional.ofNullable(connections.get(connectionId))
          .map(connection -> new ResolvedConnection(PROJECT_ROOT, connection, CHANGELOGS));
    }
  }

  private static final class FakeSecretStore implements SecretStore {
    private final Map<CredentialId, String> secrets = new HashMap<>();
    private final List<char[]> handedOut = new ArrayList<>();
    private boolean unlocked = true;
    private boolean lockOnGet;
    private boolean failDecrypt;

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
      if (lockOnGet) {
        unlocked = false;
        throw new IllegalStateException("Vault is locked");
      }
      if (failDecrypt) {
        throw new IllegalStateException("Stored secret could not be decrypted");
      }
      Optional<char[]> secret = Optional.ofNullable(secrets.get(credentialId)).map(String::toCharArray);
      secret.ifPresent(handedOut::add);
      return secret;
    }

    @Override
    public void delete(CredentialId credentialId) {
      secrets.remove(credentialId);
    }
  }

  private static final class FakeArtifactRegistry implements ArtifactRegistry {
    private final ClassLoader runtimeLoader =
        new URLClassLoader(new URL[0], LiquibaseConnectionRuntimeTest.class.getClassLoader());
    private final AtomicBoolean acquired = new AtomicBoolean();
    private final AtomicBoolean runtimeClosed = new AtomicBoolean();
    private ArtifactDescriptor descriptor = new ArtifactDescriptor(
        DRIVER_ID, "PostgreSQL", "42.7.3", RecordingDriver.class.getName(), Path.of("/drivers/pg.jar"), true, null);

    @Override
    public RegistrySnapshot scan(Path driverDir, Path extensionDir) {
      return new RegistrySnapshot(List.of(descriptor), List.of());
    }

    @Override
    public Optional<ArtifactDescriptor> findById(ArtifactId id) {
      return Optional.ofNullable(descriptor).filter(value -> value.id().equals(id));
    }

    @Override
    public ArtifactRuntime acquireRuntime(ArtifactId id) {
      acquired.set(true);
      return new ArtifactRuntime() {
        @Override
        public ClassLoader classLoader() {
          return runtimeLoader;
        }

        @Override
        public void close() {
          runtimeClosed.set(true);
        }
      };
    }
  }

  private static final class FakeTunnelGateway implements SshTunnelGateway {
    private final AtomicReference<SshTunnelRequest> request = new AtomicReference<>();
    private final AtomicBoolean closed = new AtomicBoolean();
    private boolean fail;

    @Override
    public SshTunnelSession open(SshTunnelRequest tunnelRequest) {
      if (fail) {
        throw new IllegalStateException("Unable to establish SSH tunnel", new RuntimeException("Auth fail"));
      }
      request.set(tunnelRequest);
      return new SshTunnelSession() {
        @Override
        public int localPort() {
          return 41_000;
        }

        @Override
        public void close() {
          closed.set(true);
        }
      };
    }
  }

  /** Loaded reflectively through the fake artifact loader; records what the runtime passed. */
  public static final class RecordingDriver implements Driver {
    static final AtomicReference<String> url = new AtomicReference<>();
    static final AtomicReference<String> user = new AtomicReference<>();
    static final AtomicReference<String> password = new AtomicReference<>();
    static final AtomicReference<SQLException> failure = new AtomicReference<>();
    static final AtomicBoolean returnNull = new AtomicBoolean();
    static final AtomicBoolean connectionClosed = new AtomicBoolean();

    static void reset() {
      url.set(null);
      user.set(null);
      password.set(null);
      failure.set(null);
      returnNull.set(false);
      connectionClosed.set(false);
    }

    @Override
    public Connection connect(String jdbcUrl, Properties info) throws SQLException {
      url.set(jdbcUrl);
      user.set(info.getProperty("user"));
      password.set(info.getProperty("password"));
      if (failure.get() != null) {
        throw failure.get();
      }
      if (returnNull.get()) {
        return null;
      }
      return (Connection) Proxy.newProxyInstance(
          Connection.class.getClassLoader(),
          new Class<?>[] {Connection.class},
          (proxy, method, args) -> switch (method.getName()) {
            case "close" -> {
              connectionClosed.set(true);
              yield null;
            }
            case "isClosed" -> connectionClosed.get();
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "RecordingConnection";
            default -> defaultValue(method.getReturnType());
          });
    }

    private static Object defaultValue(Class<?> type) {
      if (type == boolean.class) {
        return false;
      }
      if (type == int.class || type == long.class || type == short.class) {
        return 0;
      }
      return null;
    }

    @Override
    public boolean acceptsURL(String jdbcUrl) {
      return true;
    }

    @Override
    public DriverPropertyInfo[] getPropertyInfo(String jdbcUrl, Properties info) {
      return new DriverPropertyInfo[0];
    }

    @Override
    public int getMajorVersion() {
      return 1;
    }

    @Override
    public int getMinorVersion() {
      return 0;
    }

    @Override
    public boolean jdbcCompliant() {
      return false;
    }

    @Override
    public java.util.logging.Logger getParentLogger() {
      return java.util.logging.Logger.getGlobal();
    }
  }
}
