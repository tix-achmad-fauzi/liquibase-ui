package io.github.liquibaseui.engine.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ConnectionTester;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class JdbcConnectionTesterTest {

  @Test
  void test_whenDriverMissing_returnsDriverMissing() {
    JdbcConnectionTester tester = new JdbcConnectionTester(
        new MissingArtifactRegistry(),
        new ConnectionFailureClassifier(),
        adapters()
    );

    ConnectionTester.ConnectionTestResult result = tester.test(sampleConnection(), "secret".toCharArray());

    assertThat(result.success()).isFalse();
    assertThat(result.errorCode()).isEqualTo(ErrorCode.DRIVER_MISSING);
  }

  @Test
  void test_whenDriverPresentAndConnects_returnsSuccess() {
    JdbcConnectionTester tester = new JdbcConnectionTester(
        new InMemoryArtifactRegistry(TestDriver.class.getName()),
        new ConnectionFailureClassifier(),
        adapters()
    );

    ConnectionTester.ConnectionTestResult result = tester.test(sampleConnection(), "secret".toCharArray());

    assertThat(result.success()).isTrue();
    assertThat(result.message()).contains("successful");
  }

  private static List<RelationalEngineAdapter> adapters() {
    return List.of(
        new PostgresqlEngineAdapter(),
        new MysqlEngineAdapter(),
        new MariaDbEngineAdapter(),
        new OracleEngineAdapter(),
        new SqlServerEngineAdapter(),
        new SqliteEngineAdapter(),
        new H2EngineAdapter(),
        new CockroachDbEngineAdapter()
    );
  }

  private static DatabaseConnection sampleConnection() {
    return new DatabaseConnection(
        ConnectionId.random(),
        "demo",
        EnvironmentId.random(),
        LogicalDatabaseId.random(),
        EngineType.POSTGRESQL,
        new ConnectionEndpoint("localhost", 5432, "db", null),
        "user",
        CredentialId.random(),
        new ArtifactId("sha", "org.postgresql:postgresql:42.7.3")
    );
  }

  public static final class TestDriver implements Driver {

    @Override
    public Connection connect(String url, Properties info) {
      return (Connection) Proxy.newProxyInstance(
          Connection.class.getClassLoader(),
          new Class[]{Connection.class},
          (proxy, method, args) -> {
            if ("isClosed".equals(method.getName())) {
              return false;
            }
            if ("unwrap".equals(method.getName())) {
              throw new SQLException("unsupported");
            }
            Class<?> returnType = method.getReturnType();
            if (returnType.equals(boolean.class)) {
              return false;
            }
            if (returnType.equals(int.class) || returnType.equals(long.class) || returnType.equals(short.class)) {
              return 0;
            }
            return null;
          }
      );
    }

    @Override
    public boolean acceptsURL(String url) {
      return true;
    }

    @Override
    public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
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

  private static final class MissingArtifactRegistry implements ArtifactRegistry {

    @Override
    public RegistrySnapshot scan(java.nio.file.Path driverDir, java.nio.file.Path extensionDir) {
      return new RegistrySnapshot(List.of(), List.of());
    }

    @Override
    public Optional<ArtifactDescriptor> findById(ArtifactId id) {
      return Optional.empty();
    }

    @Override
    public ArtifactRuntime acquireRuntime(ArtifactId id) {
      throw new UnsupportedOperationException();
    }
  }

  private static final class InMemoryArtifactRegistry implements ArtifactRegistry {
    private final ArtifactId artifactId = new ArtifactId("sha", "org.postgresql:postgresql:42.7.3");
    private final ArtifactDescriptor descriptor;

    private InMemoryArtifactRegistry(String driverClassName) {
      this.descriptor = new ArtifactDescriptor(
          artifactId,
          "demo",
          "1",
          driverClassName,
          java.nio.file.Path.of("/tmp/demo.jar"),
          true,
          null
      );
    }

    @Override
    public RegistrySnapshot scan(java.nio.file.Path driverDir, java.nio.file.Path extensionDir) {
      return new RegistrySnapshot(List.of(descriptor), List.of());
    }

    @Override
    public Optional<ArtifactDescriptor> findById(ArtifactId id) {
      return artifactId.equals(id) ? Optional.of(descriptor) : Optional.empty();
    }

    @Override
    public ArtifactRuntime acquireRuntime(ArtifactId id) {
      return new ArtifactRuntime() {
        @Override
        public ClassLoader classLoader() {
          return TestDriver.class.getClassLoader();
        }

        @Override
        public void close() {
          // no-op for test
        }
      };
    }
  }
}
