package io.github.liquibaseui.engine.mongodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ArtifactBundleRef;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;

class MongoDbEngineAdapterTest {

  private final MongoDbEngineAdapter adapter = new MongoDbEngineAdapter();

  @Test
  void engineType_returnsMongoDb() {
    assertThat(adapter.engineType()).isEqualTo(EngineType.MONGODB);
  }

  @Test
  void connectionString_whenMongoConnection_returnsConfiguredConnectionString() {
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev",
        EnvironmentId.random(),
        LogicalDatabaseId.random(),
        EngineType.MONGODB,
        ConnectionEndpoint.mongo("mongodb://localhost:27017/orders", "orders"),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-mongo-core", "org.mongodb:mongodb-driver-sync:5.1.2"),
        new ArtifactBundleRef("sha256-liquibase-mongodb", List.of("sha256-mongodb-driver"))
    );

    assertThat(adapter.connectionString(connection)).isEqualTo("mongodb://localhost:27017/orders");
    assertThat(adapter.databaseName(connection)).isEqualTo("orders");
  }

  @Test
  void connectionString_whenRelationalConnection_throwsValidationError() {
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev",
        EnvironmentId.random(),
        LogicalDatabaseId.random(),
        EngineType.POSTGRESQL,
        new ConnectionEndpoint("localhost", 5432, "orders", null),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-postgres", "org.postgresql:postgresql:42.7.3")
    );

    assertThatThrownBy(() -> adapter.connectionString(connection))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }
}
