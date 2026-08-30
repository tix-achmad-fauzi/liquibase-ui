package io.github.liquibaseui.store.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ArtifactBundleRef;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProjectDescriptorRepositoryTest {

  @TempDir
  Path tempDir;

  @Test
  void saveAndLoad_whenValidProject_roundTripsDescriptor() {
    Path appHome = tempDir.resolve("app-home");
    Path root = tempDir.resolve("workspace");
    ProjectDescriptorRepository repository = new ProjectDescriptorRepository(appHome);

    Environment environment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase logicalDatabase = new LogicalDatabase(
        LogicalDatabaseId.random(),
        "orders",
        new ChangelogRoots(Path.of("db/orders/ddl/changelog.yaml"), null)
    );
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev",
        environment.id(),
        logicalDatabase.id(),
        EngineType.POSTGRESQL,
        new ConnectionEndpoint("localhost", 5432, "orders", null),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-demo", "org.postgresql:postgresql:42.7.3")
    );

    Project project = new Project(
        ProjectId.random(),
        "Sample project",
        1,
        root,
        List.of(environment),
        List.of(logicalDatabase),
        List.of(connection)
    );

    repository.save(project);
    Project loaded = repository.load(root).orElseThrow();

    assertThat(loaded.name()).isEqualTo(project.name());
    assertThat(loaded.logicalDatabases()).hasSize(1);
    assertThat(loaded.connections()).hasSize(1);
    assertThat(repository.recentProjects()).contains(root.toAbsolutePath().normalize());
  }

  @Test
  void saveAndLoad_whenMongoConnection_roundTripsMongoDescriptor() throws Exception {
    Path appHome = tempDir.resolve("app-home");
    Path root = tempDir.resolve("workspace");
    ProjectDescriptorRepository repository = new ProjectDescriptorRepository(appHome);

    Environment environment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase logicalDatabase = new LogicalDatabase(
        LogicalDatabaseId.random(),
        "orders",
        new ChangelogRoots(Path.of("db/orders/ddl/changelog.yaml"), null)
    );
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev-mongo",
        environment.id(),
        logicalDatabase.id(),
        EngineType.MONGODB,
        ConnectionEndpoint.mongo("mongodb://localhost:27017/orders", "orders"),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("sha256-mongo-core", "org.mongodb:mongodb-driver-sync:5.1.2"),
        new ArtifactBundleRef(
            "sha256-liquibase-mongodb",
            List.of("sha256-mongodb-driver")
        )
    );

    Project project = new Project(
        ProjectId.random(),
        "Sample project",
        1,
        root,
        List.of(environment),
        List.of(logicalDatabase),
        List.of(connection)
    );

    repository.save(project);
    Project loaded = repository.load(root).orElseThrow();

    DatabaseConnection loadedConnection = loaded.connections().get(0);
    assertThat(loadedConnection.engine()).isEqualTo(EngineType.MONGODB);
    assertThat(loadedConnection.endpoint().connectionStringOptional())
        .contains("mongodb://localhost:27017/orders");
    assertThat(loadedConnection.endpoint().host()).isNull();
    assertThat(loadedConnection.endpoint().port()).isZero();
    assertThat(loadedConnection.artifactBundleRefOptional())
        .map(ArtifactBundleRef::extensionSha256)
        .contains("sha256-liquibase-mongodb");
    assertThat(loadedConnection.artifactBundleRefOptional().orElseThrow().dependencySha256())
        .containsExactly("sha256-mongodb-driver");

    String descriptor = Files.readString(root.resolve("liquibase-ui.yaml"));
    assertThat(descriptor).contains("connectionString: \"mongodb://localhost:27017/orders\"");
    assertThat(descriptor).doesNotContain("port: 0");
  }

  @Test
  void load_whenDescriptorContainsSecretLikeKey_rejectsFile() throws Exception {
    Path root = tempDir.resolve("workspace");
    Files.createDirectories(root);
    Files.writeString(
        root.resolve("liquibase-ui.yaml"),
        """
        schemaVersion: 1
        project:
          id: "b90f8d9a-cf04-4b73-8fc5-cf0f86050d2d"
          name: "demo"
        environments:
          - id: "f0fd0b61-2e52-4a80-a775-84ed235344fb"
            name: "dev"
            rank: 1
            protectedEnvironment: false
        logicalDatabases:
          - id: "3ac2ae61-a354-450f-9776-9449dab7a103"
            name: "orders"
            changelogs:
              ddl: "db/orders/ddl/master.yaml"
        connections:
          - id: "52354fe7-e047-4d13-b5ce-a4b6dfde4cd3"
            name: "orders-dev"
            environmentId: "f0fd0b61-2e52-4a80-a775-84ed235344fb"
            logicalDatabaseId: "3ac2ae61-a354-450f-9776-9449dab7a103"
            engine: "POSTGRESQL"
            endpoint:
              host: "localhost"
              port: 5432
              database: "orders"
            username: "orders_app"
            credentialRef: "b121db06-d479-4295-a391-17d14b2fea18"
            password: "this-must-not-exist"
            artifactRef:
              sha256: "sha"
              mavenCoordinates: "org.postgresql:postgresql:42.7.3"
        """
    );

    ProjectDescriptorRepository repository = new ProjectDescriptorRepository(tempDir.resolve("app-home"));
    assertThatThrownBy(() -> repository.load(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("secret-like key");
  }

  @Test
  void load_whenChangelogEscapesRoot_rejectsFile() throws Exception {
    Path root = tempDir.resolve("workspace");
    Files.createDirectories(root);
    Files.writeString(
        root.resolve("liquibase-ui.yaml"),
        """
        schemaVersion: 1
        project:
          id: "b90f8d9a-cf04-4b73-8fc5-cf0f86050d2d"
          name: "demo"
        environments:
          - id: "f0fd0b61-2e52-4a80-a775-84ed235344fb"
            name: "dev"
            rank: 1
            protectedEnvironment: false
        logicalDatabases:
          - id: "3ac2ae61-a354-450f-9776-9449dab7a103"
            name: "orders"
            changelogs:
              ddl: "../outside.yaml"
        """
    );

    ProjectDescriptorRepository repository = new ProjectDescriptorRepository(tempDir.resolve("app-home"));
    assertThatThrownBy(() -> repository.load(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("inside project root");
  }

  @Test
  void load_whenDmlRootEqualsDdlRoot_rejectsFile() throws Exception {
    Path root = tempDir.resolve("workspace");
    Files.createDirectories(root);
    Files.writeString(
        root.resolve("liquibase-ui.yaml"),
        """
        schemaVersion: 1
        project:
          id: "b90f8d9a-cf04-4b73-8fc5-cf0f86050d2d"
          name: "demo"
        environments:
          - id: "f0fd0b61-2e52-4a80-a775-84ed235344fb"
            name: "dev"
            rank: 1
            protectedEnvironment: false
        logicalDatabases:
          - id: "3ac2ae61-a354-450f-9776-9449dab7a103"
            name: "orders"
            changelogs:
              ddl: "db/orders/changelog.yaml"
              dml: "db/orders/changelog.yaml"
        """
    );

    ProjectDescriptorRepository repository = new ProjectDescriptorRepository(tempDir.resolve("app-home"));
    assertThatThrownBy(() -> repository.load(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("different from DDL");
  }
}
