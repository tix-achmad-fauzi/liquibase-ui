package io.github.liquibaseui.app.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup.ResolvedConnection;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class OpenProjectRegistryTest {

  private static final Path ROOT = Path.of("/workspace/orders");
  private static final EnvironmentId DEV = EnvironmentId.random();
  private static final LogicalDatabase ORDERS_DB = new LogicalDatabase(
      LogicalDatabaseId.random(), "orders", new ChangelogRoots(Path.of("db/orders.yaml"), Path.of("db/orders-dml.yaml")));

  private final OpenProjectRegistry registry = new OpenProjectRegistry();

  @Test
  void resolve_whenProjectOpen_returnsRootAndConnection() {
    DatabaseConnection connection = connection("orders-dev");
    registry.register("session-a", project(ROOT, connection));

    ResolvedConnection resolved = registry.resolve(connection.id()).orElseThrow();

    assertThat(resolved.projectRoot()).isEqualTo(ROOT);
    assertThat(resolved.connection()).isEqualTo(connection);
    assertThat(resolved.changelogs()).isEqualTo(ORDERS_DB.changelogs());
    assertThat(registry.resolve(ConnectionId.random())).isEmpty();
  }

  @Test
  void release_keepsProjectWhileAnotherSessionHoldsIt() {
    DatabaseConnection connection = connection("orders-dev");
    registry.register("session-a", project(ROOT, connection));
    registry.register("session-b", project(ROOT, connection));

    registry.release("session-a", ROOT);
    assertThat(registry.resolve(connection.id())).isPresent();

    registry.release("session-b", Path.of("/workspace/./orders"));
    assertThat(registry.resolve(connection.id())).isEmpty();
    assertThat(registry.isOpen(ROOT)).isFalse();
  }

  @Test
  void release_bySessionThatNeverOpenedProject_changesNothing() {
    DatabaseConnection connection = connection("orders-dev");
    registry.register("session-a", project(ROOT, connection));

    registry.release("session-z", ROOT);

    assertThat(registry.resolve(connection.id())).isPresent();
  }

  @Test
  void releaseAll_dropsEverythingHeldOnlyByThatSession() {
    DatabaseConnection orders = connection("orders-dev");
    DatabaseConnection billing = connection("billing-dev");
    Path billingRoot = Path.of("/workspace/billing");
    registry.register("session-a", project(ROOT, orders));
    registry.register("session-a", project(billingRoot, billing));
    registry.register("session-b", project(billingRoot, billing));

    registry.releaseAll("session-a");

    assertThat(registry.resolve(orders.id())).isEmpty();
    assertThat(registry.resolve(billing.id())).isPresent();
  }

  @Test
  void register_again_replacesSnapshotWithLatestSave() {
    DatabaseConnection original = connection("orders-dev");
    registry.register("session-a", project(ROOT, original));
    DatabaseConnection added = connection("orders-dev-2");

    registry.register("session-b", project(ROOT, original, added));

    assertThat(registry.resolve(added.id())).isPresent();
    registry.release("session-b", ROOT);
    assertThat(registry.resolve(added.id())).as("snapshot stays latest while session-a holds it").isPresent();
  }

  @Test
  void resolve_whenSameConnectionOpenUnderTwoRoots_refusesToGuess() {
    DatabaseConnection connection = connection("orders-dev");
    registry.register("session-a", project(ROOT, connection));
    registry.register("session-b", project(Path.of("/workspace/orders-clone"), connection));

    assertThatThrownBy(() -> registry.resolve(connection.id()))
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
  }

  @Test
  void resolve_whenLogicalDatabaseMissing_failsWithValidationFailed() {
    DatabaseConnection orphan = new DatabaseConnection(
        ConnectionId.random(), "orphan", DEV, LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint("db", 5432, "orders", null), "app", CredentialId.random(),
        new ArtifactId("sha", "org.postgresql:postgresql:42.7.3"));
    registry.register("session-a", project(ROOT, orphan));

    assertThatThrownBy(() -> registry.resolve(orphan.id()))
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
  }

  @Test
  void register_whenOwnerBlank_rejects() {
    assertThatThrownBy(() -> registry.register(" ", project(ROOT))).isInstanceOf(IllegalArgumentException.class);
  }

  private static Project project(Path root, DatabaseConnection... connections) {
    return new Project(
        ProjectId.random(), "orders", 1, root,
        List.of(new Environment(DEV, "dev", new EnvironmentRank(1), false)),
        List.of(ORDERS_DB),
        List.of(connections));
  }

  private static DatabaseConnection connection(String name) {
    return new DatabaseConnection(
        ConnectionId.random(), name, DEV, ORDERS_DB.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint("db", 5432, "orders", null), "app", CredentialId.random(),
        new ArtifactId("sha", "org.postgresql:postgresql:42.7.3"));
  }
}
