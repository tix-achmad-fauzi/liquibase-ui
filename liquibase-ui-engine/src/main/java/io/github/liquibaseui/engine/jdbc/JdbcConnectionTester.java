package io.github.liquibaseui.engine.jdbc;

import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ConnectionTester;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Function;
import java.util.stream.Collectors;

public class JdbcConnectionTester implements ConnectionTester {

  private final ArtifactRegistry artifactRegistry;
  private final ConnectionFailureClassifier failureClassifier;
  private final Map<io.github.liquibaseui.core.domain.project.EngineType, RelationalEngineAdapter> adapters;

  public JdbcConnectionTester(
      ArtifactRegistry artifactRegistry,
      ConnectionFailureClassifier failureClassifier,
      List<RelationalEngineAdapter> adapters
  ) {
    this.artifactRegistry = Objects.requireNonNull(artifactRegistry, "artifactRegistry is required");
    this.failureClassifier = Objects.requireNonNull(failureClassifier, "failureClassifier is required");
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

    String jdbcUrl = connection.endpoint().jdbcUrlOverrideOptional().orElseGet(() -> adapter.buildJdbcUrl(connection.endpoint()));

    try (ArtifactRegistry.ArtifactRuntime runtime = artifactRegistry.acquireRuntime(connection.artifactRef())) {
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
