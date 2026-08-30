package io.github.liquibaseui.core.domain.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class DatabaseConnectionTest {

  @Test
  void constructor_whenMongoConnectionWithoutBundle_throwsValidationError() {
    assertThatThrownBy(() -> new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev",
        EnvironmentId.random(),
        LogicalDatabaseId.random(),
        EngineType.MONGODB,
        ConnectionEndpoint.mongo("mongodb://localhost:27017/orders", "orders"),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-core", "org.mongodb:mongodb-driver-sync:5.1.2")
    )).isInstanceOf(NullPointerException.class)
        .hasMessageContaining("artifact bundle ref is required for non-JDBC engines");
  }

  @Test
  void constructor_whenJdbcEngineUsesConnectionString_throwsValidationError() {
    assertThatThrownBy(() -> new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev",
        EnvironmentId.random(),
        LogicalDatabaseId.random(),
        EngineType.POSTGRESQL,
        new ConnectionEndpoint("localhost", 5432, "orders", null, "mongodb://localhost:27017/orders"),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-postgres", "org.postgresql:postgresql:42.7.3")
    )).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("JDBC engines must not define");
  }

  @Test
  void constructor_whenMongoConnectionWithBundle_acceptsNonJdbcEndpoint() {
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev",
        EnvironmentId.random(),
        LogicalDatabaseId.random(),
        EngineType.MONGODB,
        ConnectionEndpoint.mongo("mongodb://localhost:27017/orders", "orders"),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-core", "org.mongodb:mongodb-driver-sync:5.1.2"),
        new ArtifactBundleRef("sha256-extension", List.of("sha256-driver"))
    );

    assertThat(connection.endpoint().supportsJdbc()).isFalse();
    assertThat(connection.artifactBundleRefOptional()).isPresent();
  }
}
