package io.github.liquibaseui.app.view.drivers;

import io.github.liquibaseui.core.domain.project.ArtifactId;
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
import java.nio.file.Path;
import java.util.List;

/** Builds a project whose connections reference the given driver artifacts. */
final class MissingDriversFixtures {

  private MissingDriversFixtures() {
  }

  static Project projectNeeding(ArtifactId... artifacts) {
    Environment environment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders",
        new ChangelogRoots(Path.of("ddl/changelog.yaml"), null));
    List<DatabaseConnection> connections = java.util.Arrays.stream(artifacts)
        .map(artifact -> new DatabaseConnection(ConnectionId.random(), "orders@dev", environment.id(), orders.id(),
            EngineType.POSTGRESQL, new ConnectionEndpoint("dev-db", 5432, "orders", null), "orders_app",
            CredentialId.random(), artifact))
        .toList();
    return new Project(ProjectId.random(), "orders-service", 1, Path.of("."), List.of(environment),
        List.of(orders), connections);
  }
}
