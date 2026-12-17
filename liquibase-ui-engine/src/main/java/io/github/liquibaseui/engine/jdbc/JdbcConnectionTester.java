package io.github.liquibaseui.engine.jdbc;

import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ConnectionTester;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway.SshTunnelRequest;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway.SshTunnelSession;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tests a JDBC connection with the isolated driver ({@code Driver.connect()}, never
 * {@code DriverManager}). When the connection has an SSH tunnel profile, the tunnel is opened first
 * and the driver connects through {@value #TUNNEL_LOCAL_HOST}, as {@code LiquibaseConnectionRuntime}
 * does; the tunnel is closed with the test. A URL override cannot be combined with a tunnel.
 */
public class JdbcConnectionTester implements ConnectionTester {

  static final String TUNNEL_LOCAL_HOST = "127.0.0.1";

  private final ArtifactRegistry artifactRegistry;
  private final ConnectionFailureClassifier failureClassifier;
  private final Map<io.github.liquibaseui.core.domain.project.EngineType, RelationalEngineAdapter> adapters;
  private final SshTunnelGateway tunnelGateway;

  /** Without a tunnel gateway: connections with an SSH tunnel profile fail the test. */
  public JdbcConnectionTester(
      ArtifactRegistry artifactRegistry,
      ConnectionFailureClassifier failureClassifier,
      List<RelationalEngineAdapter> adapters
  ) {
    this(artifactRegistry, failureClassifier, adapters, null);
  }

  public JdbcConnectionTester(
      ArtifactRegistry artifactRegistry,
      ConnectionFailureClassifier failureClassifier,
      List<RelationalEngineAdapter> adapters,
      SshTunnelGateway tunnelGateway
  ) {
    this.artifactRegistry = Objects.requireNonNull(artifactRegistry, "artifactRegistry is required");
    this.failureClassifier = Objects.requireNonNull(failureClassifier, "failureClassifier is required");
    this.tunnelGateway = tunnelGateway;
    this.adapters = Objects.requireNonNull(adapters, "adapters are required").stream()
        .collect(Collectors.toUnmodifiableMap(RelationalEngineAdapter::engineType, Function.identity()));
  }

  @Override
  public ConnectionTestResult test(DatabaseConnection connection, char[] password) {
    Objects.requireNonNull(connection, "connection is required");
    Objects.requireNonNull(password, "password is required");

    ArtifactRegistry.ArtifactDescriptor descriptor = artifactRegistry.findById(connection.artifactRef())
        .orElse(null);
    if (descriptor == null) {
      return ConnectionTestResult.failure(
          ErrorCode.DRIVER_MISSING,
          "Referenced driver was not found: " + connection.artifactRef().mavenCoordinates()
      );
    }

    RelationalEngineAdapter adapter = adapters.get(connection.engine());
    if (adapter == null) {
      return ConnectionTestResult.failure(ErrorCode.DRIVER_INVALID, "No adapter found for engine " + connection.engine());
    }

    Optional<DatabaseConnection.SshTunnelProfile> tunnelProfile = connection.sshTunnelProfileOptional();
    if (tunnelProfile.isPresent() && connection.endpoint().jdbcUrlOverrideOptional().isPresent()) {
      return ConnectionTestResult.failure(
          ErrorCode.VALIDATION_FAILED,
          "A JDBC URL override cannot be combined with an SSH tunnel; use host, port and database"
      );
    }
    if (tunnelProfile.isPresent() && tunnelGateway == null) {
      return ConnectionTestResult.failure(ErrorCode.VALIDATION_FAILED, "SSH tunnels are not available");
    }

    try (ArtifactRegistry.ArtifactRuntime runtime = artifactRegistry.acquireRuntime(connection.artifactRef());
         SshTunnelSession tunnel = tunnelProfile.isPresent() ? openTunnel(tunnelProfile.get()) : null) {
      String jdbcUrl = jdbcUrl(connection, adapter, tunnel);
      Driver driver = instantiateDriver(runtime.classLoader(), descriptor.driverClass());
      Properties properties = new Properties();
      properties.setProperty("user", connection.username());
      properties.setProperty("password", new String(password));

      try (Connection ignored = driver.connect(jdbcUrl, properties)) {
        return ConnectionTestResult.success("Connection successful");
      }
    } catch (CoreException exception) {
      return ConnectionTestResult.failure(exception.getCode(), exception.getMessage());
    } catch (SQLException exception) {
      ErrorCode code = failureClassifier.classify(exception);
      return ConnectionTestResult.failure(code, exception.getMessage());
    } catch (Exception exception) {
      return ConnectionTestResult.failure(ErrorCode.UNEXPECTED_ENGINE_ERROR, exception.getMessage());
    }
  }

  private SshTunnelSession openTunnel(DatabaseConnection.SshTunnelProfile profile) {
    try {
      return tunnelGateway.open(new SshTunnelRequest(
          profile.sshHost(),
          profile.sshPort(),
          profile.sshUser(),
          profile.privateKeyPath(),
          profile.remoteHost(),
          profile.remotePort(),
          profile.localPort() == null ? 0 : profile.localPort()
      ));
    } catch (RuntimeException failure) {
      // The cause text may carry key paths or host details; only the target is reported.
      throw new CoreException(
          ErrorCode.HOST_UNREACHABLE,
          "SSH tunnel to " + profile.sshHost() + ":" + profile.sshPort() + " failed",
          failure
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

  private Driver instantiateDriver(ClassLoader classLoader, String className) {
    if (className == null || className.isBlank()) {
      throw new CoreException(ErrorCode.DRIVER_INVALID, "JDBC driver class was not found in artifact metadata");
    }
    try {
      Class<?> driverClass = Class.forName(className, true, classLoader);
      Object instance = driverClass.getDeclaredConstructor().newInstance();
      if (!(instance instanceof Driver driver)) {
        throw new CoreException(ErrorCode.DRIVER_INVALID, "Configured class is not a java.sql.Driver: " + className);
      }
      return driver;
    } catch (CoreException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new CoreException(ErrorCode.DRIVER_INVALID, "Failed to initialize driver: " + className, exception);
    }
  }
}
