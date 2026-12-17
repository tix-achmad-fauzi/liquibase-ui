package io.github.liquibaseui.engine.runtime;

import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup.ResolvedConnection;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.jdbc.RelationalEngineAdapter;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway.SshTunnelRequest;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway.SshTunnelSession;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Function;
import java.util.stream.Collectors;
import liquibase.Scope;
import liquibase.database.Database;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opens one real database connection per operation and closes it afterwards; no pooling
 * (docs/v7/TECH.md §9.2).
 *
 * <ol>
 *   <li>Resolve the descriptor through {@link ConnectionDescriptorLookup}.</li>
 *   <li>Read the credential from the shared vault ({@code VAULT_LOCKED} when locked); the
 *       {@code char[]} is wiped after connecting.</li>
 *   <li>Load the driver from its isolated artifact class loader and call {@link Driver#connect}.
 *       {@code DriverManager} is never used.</li>
 *   <li>Open the SSH tunnel first when the connection has one; it is closed with the operation.</li>
 *   <li>Wrap the connection in a Liquibase {@link Database}.</li>
 * </ol>
 *
 * <p><b>Class loaders.</b> The thread-context class loader is the isolated driver loader for the
 * whole call (drivers that read it find their own resources) and is restored in {@code finally}.
 * Liquibase, however, resolves its own services through its scope class loader and falls back to
 * the context class loader; the isolated loader cannot see Liquibase, and Liquibase caches factories
 * process-wide: a factory first built under the isolated loader stays empty for the whole JVM. The
 * runtime therefore initializes Liquibase's root scope before switching, and opens the
 * {@link Database}, runs the work and closes it in a child scope whose class loader is Liquibase's
 * own. Only {@link Driver#connect} runs outside that scope.
 *
 * <p>Liquibase's per-database lock/history service caches are cleared when no operation is in
 * flight ({@link LiquibaseServiceCaches}), so a long-running server does not accumulate them.
 *
 * <p>Every failure becomes a typed {@link CoreException}; SQL failures go through
 * {@link ConnectionFailureClassifier}, and messages are redacted.
 */
public class LiquibaseConnectionRuntime {

  public static final String NOT_OPEN_MESSAGE = "connection not open in any project";
  static final String TUNNEL_LOCAL_HOST = "127.0.0.1";

  private static final Logger LOG = LoggerFactory.getLogger(LiquibaseConnectionRuntime.class);
  private static final ClassLoader LIQUIBASE_CLASS_LOADER = Scope.class.getClassLoader();

  private final ConnectionDescriptorLookup lookup;
  private final SecretStore secretStore;
  private final ArtifactRegistry artifactRegistry;
  private final Map<EngineType, RelationalEngineAdapter> adapters;
  private final SshTunnelGateway tunnelGateway;
  private final ConnectionFailures failures;
  private final LiquibaseDatabaseOpener databaseOpener;

  public LiquibaseConnectionRuntime(
      ConnectionDescriptorLookup lookup,
      SecretStore secretStore,
      ArtifactRegistry artifactRegistry,
      List<RelationalEngineAdapter> adapters,
      SshTunnelGateway tunnelGateway,
      ConnectionFailureClassifier failureClassifier
  ) {
    this(lookup, secretStore, artifactRegistry, adapters, tunnelGateway, failureClassifier,
        LiquibaseDatabaseOpener.liquibase());
  }

  public LiquibaseConnectionRuntime(
      ConnectionDescriptorLookup lookup,
      SecretStore secretStore,
      ArtifactRegistry artifactRegistry,
      List<RelationalEngineAdapter> adapters,
      SshTunnelGateway tunnelGateway,
      ConnectionFailureClassifier failureClassifier,
      LiquibaseDatabaseOpener databaseOpener
  ) {
    this.lookup = Objects.requireNonNull(lookup, "lookup is required");
    this.secretStore = Objects.requireNonNull(secretStore, "secretStore is required");
    this.artifactRegistry = Objects.requireNonNull(artifactRegistry, "artifactRegistry is required");
    this.adapters = Objects.requireNonNull(adapters, "adapters are required").stream()
        .collect(Collectors.toUnmodifiableMap(RelationalEngineAdapter::engineType, Function.identity()));
    this.tunnelGateway = Objects.requireNonNull(tunnelGateway, "tunnelGateway is required");
    this.failures = new ConnectionFailures(Objects.requireNonNull(failureClassifier, "failureClassifier is required"));
    this.databaseOpener = Objects.requireNonNull(databaseOpener, "databaseOpener is required");
  }

  /** Work run against an open database; may throw anything, which is mapped to a typed failure. */
  @FunctionalInterface
  public interface DatabaseWork<T> {
    T run(OpenDatabase database) throws Exception;
  }

  /**
   * Opens the connection, runs {@code work} and closes everything, also on failure.
   *
   * @throws CoreException {@code VALIDATION_FAILED} (not open, no JDBC runtime, missing credential,
   *     URL override with tunnel), {@code VAULT_LOCKED}, {@code VAULT_PASSWORD_INVALID},
   *     {@code DRIVER_MISSING}, {@code DRIVER_INVALID}, {@code HOST_UNREACHABLE},
   *     {@code AUTHENTICATION_FAILED}, {@code DATABASE_NOT_FOUND} or {@code UNEXPECTED_ENGINE_ERROR}
   */
  public <T> T withDatabase(ConnectionId connectionId, DatabaseWork<T> work) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(work, "work is required");
    ResolvedConnection resolved = lookup.resolve(connectionId)
        .orElseThrow(() -> new CoreException(ErrorCode.VALIDATION_FAILED, NOT_OPEN_MESSAGE));
    DatabaseConnection connection = resolved.connection();
    RelationalEngineAdapter adapter = jdbcAdapter(connection);
    ArtifactRegistry.ArtifactDescriptor driverArtifact = artifactRegistry.findById(connection.artifactRef())
        .orElseThrow(() -> new CoreException(
            ErrorCode.DRIVER_MISSING,
            "Referenced driver was not found: " + connection.artifactRef().mavenCoordinates()
        ));
    requireTunnelCompatibleUrl(connection);

    // Liquibase must build its root scope (service locator, configuration) with its own class
    // loader visible, before the context class loader becomes the isolated driver loader.
    Scope.getCurrentScope();

    char[] password = credential(connection);
    Thread thread = Thread.currentThread();
    ClassLoader previousContextLoader = thread.getContextClassLoader();
    try (ArtifactRegistry.ArtifactRuntime driverRuntime = artifactRegistry.acquireRuntime(connection.artifactRef());
         SshTunnelSession tunnel = openTunnel(connection)) {
      thread.setContextClassLoader(driverRuntime.classLoader());
      String jdbcUrl = jdbcUrl(connection, adapter, tunnel);
      Driver driver = IsolatedDriverLoader.load(driverRuntime.classLoader(), driverArtifact.driverClass());
      Connection jdbcConnection = connect(driver, jdbcUrl, connection.username(), password);
      Arrays.fill(password, '\0');
      LOG.debug("Opened connection {} ({})", connection.name(), connection.engine());
      return Scope.child(
          Map.of(Scope.Attr.classLoader.name(), LIQUIBASE_CLASS_LOADER),
          () -> runAndClose(resolved, jdbcConnection, work)
      );
    } catch (Exception failure) {
      throw failures.map("Operation on connection '" + connection.name() + "'", failure);
    } finally {
      Arrays.fill(password, '\0');
      thread.setContextClassLoader(previousContextLoader);
    }
  }

  /** Runs inside the Liquibase child scope: opening, work and closing all touch Liquibase services. */
  private <T> T runAndClose(ResolvedConnection resolved, Connection jdbcConnection, DatabaseWork<T> work)
      throws Exception {
    Database database = null;
    LiquibaseServiceCaches.enter();
    try {
      database = databaseOpener.open(jdbcConnection);
      return work.run(new OpenDatabase(resolved.projectRoot(), resolved.connection(), resolved.changelogs(), database));
    } finally {
      close(database, jdbcConnection, resolved.connection().name());
      LiquibaseServiceCaches.exit();
    }
  }

  private RelationalEngineAdapter jdbcAdapter(DatabaseConnection connection) {
    if (!connection.engine().capabilities().supportsJdbc()) {
      throw new CoreException(
          ErrorCode.VALIDATION_FAILED,
          "Engine " + connection.engine() + " has no JDBC/Liquibase runtime"
      );
    }
    RelationalEngineAdapter adapter = adapters.get(connection.engine());
    if (adapter == null) {
      throw new CoreException(ErrorCode.DRIVER_INVALID, "No adapter found for engine " + connection.engine());
    }
    return adapter;
  }

  private char[] credential(DatabaseConnection connection) {
    if (!secretStore.isUnlocked()) {
      throw vaultLocked();
    }
    Optional<char[]> secret;
    try {
      secret = secretStore.get(connection.credentialRef());
    } catch (IllegalStateException failure) {
      if (!secretStore.isUnlocked()) {
        throw vaultLocked();
      }
      throw new CoreException(
          ErrorCode.VAULT_PASSWORD_INVALID,
          "Stored credential could not be decrypted; the vault may have been unlocked with a different master password"
      );
    }
    return secret.orElseThrow(() -> new CoreException(
        ErrorCode.VALIDATION_FAILED,
        "No credential is stored for connection '" + connection.name() + "'"
    ));
  }

  private static CoreException vaultLocked() {
    return new CoreException(ErrorCode.VAULT_LOCKED, "The vault is locked; an ADMIN must unlock it");
  }

  private static void requireTunnelCompatibleUrl(DatabaseConnection connection) {
    if (connection.sshTunnelProfileOptional().isPresent()
        && connection.endpoint().jdbcUrlOverrideOptional().isPresent()) {
      throw new CoreException(
          ErrorCode.VALIDATION_FAILED,
          "A JDBC URL override cannot be combined with an SSH tunnel; use host, port and database"
      );
    }
  }

  private SshTunnelSession openTunnel(DatabaseConnection connection) {
    Optional<DatabaseConnection.SshTunnelProfile> profile = connection.sshTunnelProfileOptional();
    if (profile.isEmpty()) {
      return null;
    }
    DatabaseConnection.SshTunnelProfile tunnel = profile.get();
    try {
      return tunnelGateway.open(new SshTunnelRequest(
          tunnel.sshHost(),
          tunnel.sshPort(),
          tunnel.sshUser(),
          tunnel.privateKeyPath(),
          tunnel.remoteHost(),
          tunnel.remotePort(),
          tunnel.localPort() == null ? 0 : tunnel.localPort()
      ));
    } catch (RuntimeException failure) {
      throw new CoreException(
          ErrorCode.HOST_UNREACHABLE,
          ConnectionFailures.redact("SSH tunnel to " + tunnel.sshHost() + ":" + tunnel.sshPort() + " failed: "
              + (failure.getCause() == null ? failure.getMessage() : failure.getCause().getMessage()))
      );
    }
  }

  private static String jdbcUrl(DatabaseConnection connection, RelationalEngineAdapter adapter, SshTunnelSession tunnel) {
    if (tunnel != null) {
      return adapter.buildJdbcUrl(new ConnectionEndpoint(
          TUNNEL_LOCAL_HOST, tunnel.localPort(), connection.endpoint().database(), null));
    }
    return connection.endpoint().jdbcUrlOverrideOptional()
        .orElseGet(() -> adapter.buildJdbcUrl(connection.endpoint()));
  }

  private static Connection connect(Driver driver, String jdbcUrl, String username, char[] password)
      throws SQLException {
    Properties properties = new Properties();
    properties.setProperty("user", username);
    properties.setProperty("password", new String(password));
    try {
      Connection jdbcConnection = driver.connect(jdbcUrl, properties);
      if (jdbcConnection == null) {
        throw new CoreException(
            ErrorCode.DRIVER_INVALID,
            ConnectionFailures.redact("Driver " + driver.getClass().getName() + " does not accept the URL " + jdbcUrl)
        );
      }
      return jdbcConnection;
    } finally {
      properties.clear();
    }
  }

  private static void close(Database database, Connection jdbcConnection, String connectionName) {
    if (database != null) {
      try {
        database.close();
      } catch (Exception failure) {
        LOG.warn("Closing Liquibase database for connection {} failed: {}", connectionName,
            ConnectionFailures.redact(String.valueOf(failure.getMessage())));
      }
    }
    try {
      if (!jdbcConnection.isClosed()) {
        jdbcConnection.close();
      }
    } catch (SQLException failure) {
      LOG.warn("Closing JDBC connection {} failed: {}", connectionName,
          ConnectionFailures.redact(String.valueOf(failure.getMessage())));
    }
  }
}
