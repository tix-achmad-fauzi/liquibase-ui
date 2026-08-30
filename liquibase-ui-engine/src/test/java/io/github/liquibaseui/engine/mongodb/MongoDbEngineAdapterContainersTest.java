package io.github.liquibaseui.engine.mongodb;

import static org.assertj.core.api.Assertions.assertThat;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import io.github.liquibaseui.core.domain.project.ArtifactBundleRef;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class MongoDbEngineAdapterContainersTest {

  @Container
  static MongoDBContainer mongodb = new MongoDBContainer("mongo:7.0");

  @Test
  void connectionString_whenMongoContainerAvailable_connectsAndPings() {
    MongoDbEngineAdapter adapter = new MongoDbEngineAdapter();
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev-mongo",
        EnvironmentId.random(),
        LogicalDatabaseId.random(),
        EngineType.MONGODB,
        ConnectionEndpoint.mongo(mongodb.getReplicaSetUrl(), "orders"),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-mongo-core", "org.mongodb:mongodb-driver-sync:5.1.2"),
        new ArtifactBundleRef("sha256-liquibase-mongodb", List.of("sha256-mongodb-driver"))
    );

    try (MongoClient client = MongoClients.create(adapter.connectionString(connection))) {
      Document result = client.getDatabase(adapter.databaseName(connection)).runCommand(new Document("ping", 1));
      assertThat(result.getDouble("ok")).isEqualTo(1.0d);
    }
  }
}
