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
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AC10: per-session project state and its registration with the server-wide registry. */
class ProjectSessionTest {

  private static final Path ORDERS_ROOT = Path.of("/workspace/orders");
  private static final Path BILLING_ROOT = Path.of("/workspace/billing");
  private static final EnvironmentId DEV = EnvironmentId.random();
  private static final LogicalDatabase ORDERS_DB = logicalDatabase("orders");
  private static final LogicalDatabase AUDIT_DB = logicalDatabase("audit");

  private final OpenProjectRegistry registry = new OpenProjectRegistry();
  private final ProjectSession session = new ProjectSession(registry);

  @Test
  void newSession_hasNoProject() {
    assertThat(session.isProjectOpen()).isFalse();
    assertThat(session.project()).isEmpty();
    assertThat(session.root()).isEmpty();
    assertThat(session.selectedLogicalDatabase()).isEmpty();
    assertThat(session.selectedConnection()).isEmpty();
  }

  @Test
  void open_registersProjectUnderItsRealRootAndSelectsFirstLogicalDatabase() {
    DatabaseConnection connection = connection("orders-dev", ORDERS_DB);
    Project descriptor = project(Path.of("orders"), connection);

    session.open(descriptor, ORDERS_ROOT);

    assertThat(session.root()).contains(ORDERS_ROOT);
    assertThat(session.project().orElseThrow().rootPath()).isEqualTo(ORDERS_ROOT);
    assertThat(session.selectedLogicalDatabase()).contains(ORDERS_DB);
    assertThat(registry.resolve(connection.id()).orElseThrow().projectRoot()).isEqualTo(ORDERS_ROOT);
  }

  @Test
  void open_anotherProject_releasesThePreviousOne() {
    DatabaseConnection orders = connection("orders-dev", ORDERS_DB);
    DatabaseConnection billing = connection("billing-dev", ORDERS_DB);
    session.open(project(ORDERS_ROOT, orders), ORDERS_ROOT);
    session.selectConnection(orders.id());

    session.open(project(BILLING_ROOT, billing), BILLING_ROOT);

    assertThat(registry.isOpen(ORDERS_ROOT)).isFalse();
    assertThat(registry.isOpen(BILLING_ROOT)).isTrue();
    assertThat(session.selectedConnection()).as("selection belongs to the old project").isEmpty();
  }

  @Test
  void open_sameRootAgain_keepsItRegistered() {
    DatabaseConnection orders = connection("orders-dev", ORDERS_DB);
    session.open(project(ORDERS_ROOT, orders), ORDERS_ROOT);

    session.open(project(ORDERS_ROOT, orders), Path.of("/workspace/./orders"));

    assertThat(registry.resolve(orders.id())).isPresent();
  }

  @Test
  void close_releasesRegistrationAndClearsState() {
    DatabaseConnection orders = connection("orders-dev", ORDERS_DB);
    session.open(project(ORDERS_ROOT, orders), ORDERS_ROOT);

    session.close();

    assertThat(session.isProjectOpen()).isFalse();
    assertThat(session.selectedLogicalDatabase()).isEmpty();
    assertThat(registry.resolve(orders.id())).isEmpty();
  }

  @Test
  void destroy_releasesEverythingThisSessionHeld() {
    DatabaseConnection orders = connection("orders-dev", ORDERS_DB);
    session.open(project(ORDERS_ROOT, orders), ORDERS_ROOT);

    session.destroy();

    assertThat(session.isProjectOpen()).isFalse();
    assertThat(registry.isOpen(ORDERS_ROOT)).isFalse();
  }

  @Test
  void twoSessions_holdIndependentProjectsAndShareRegistrations() {
    DatabaseConnection orders = connection("orders-dev", ORDERS_DB);
    DatabaseConnection billing = connection("billing-dev", ORDERS_DB);
    ProjectSession other = new ProjectSession(registry);

    session.open(project(ORDERS_ROOT, orders), ORDERS_ROOT);
    other.open(project(BILLING_ROOT, billing), BILLING_ROOT);

    assertThat(session.project().orElseThrow().connections()).containsExactly(orders);
    assertThat(other.project().orElseThrow().connections()).containsExactly(billing);
    assertThat(registry.resolve(orders.id())).isPresent();
    assertThat(registry.resolve(billing.id())).isPresent();

    other.open(project(ORDERS_ROOT, orders), ORDERS_ROOT);
    other.close();
    assertThat(registry.resolve(orders.id())).as("still held by the first session").isPresent();
    assertThat(registry.resolve(billing.id())).isEmpty();
  }

  @Test
  void selectConnection_alsoSelectsItsLogicalDatabase() {
    DatabaseConnection audit = connection("audit-dev", AUDIT_DB);
    session.open(project(ORDERS_ROOT, audit), ORDERS_ROOT);

    session.selectConnection(audit.id());

    assertThat(session.selectedConnection()).contains(audit);
    assertThat(session.selectedLogicalDatabase()).contains(AUDIT_DB);
  }

  @Test
  void selectLogicalDatabase_clearsConnectionOfAnotherDatabase() {
    DatabaseConnection orders = connection("orders-dev", ORDERS_DB);
    session.open(project(ORDERS_ROOT, orders), ORDERS_ROOT);
    session.selectConnection(orders.id());

    session.selectLogicalDatabase(AUDIT_DB.id());

    assertThat(session.selectedLogicalDatabase()).contains(AUDIT_DB);
    assertThat(session.selectedConnection()).isEmpty();
  }

  @Test
  void select_unknownIds_areRejected() {
    session.open(project(ORDERS_ROOT), ORDERS_ROOT);

    assertThatThrownBy(() -> session.selectLogicalDatabase(LogicalDatabaseId.random()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> session.selectConnection(ConnectionId.random()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void update_replacesSnapshotAndKeepsSelectionsThatStillExist() {
    DatabaseConnection orders = connection("orders-dev", ORDERS_DB);
    DatabaseConnection added = connection("orders-qa", ORDERS_DB);
    session.open(project(Path.of("orders"), orders), ORDERS_ROOT);
    session.selectConnection(orders.id());

    session.update(project(Path.of("orders"), orders, added));

    assertThat(session.project().orElseThrow().rootPath()).isEqualTo(ORDERS_ROOT);
    assertThat(session.selectedConnection()).contains(orders);
    assertThat(registry.resolve(added.id())).isPresent();

    session.update(project(ORDERS_ROOT, added));
    assertThat(session.selectedConnection()).as("removed connection is deselected").isEmpty();
    assertThat(registry.resolve(orders.id())).isEmpty();
  }

  @Test
  void update_withoutOpenProject_isRejected() {
    assertThatThrownBy(() -> session.update(project(ORDERS_ROOT))).isInstanceOf(IllegalStateException.class);
  }

  private static Project project(Path root, DatabaseConnection... connections) {
    return new Project(
        ProjectId.random(), "orders", 1, root,
        List.of(new Environment(DEV, "dev", new EnvironmentRank(1), false)),
        List.of(ORDERS_DB, AUDIT_DB),
        List.of(connections));
  }

  private static LogicalDatabase logicalDatabase(String name) {
    return new LogicalDatabase(
        LogicalDatabaseId.random(), name, new ChangelogRoots(Path.of("db/" + name + ".yaml"), null));
  }

  private static DatabaseConnection connection(String name, LogicalDatabase database) {
    return new DatabaseConnection(
        ConnectionId.random(), name, DEV, database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint("db", 5432, "orders", null), "app", CredentialId.random(),
        new ArtifactId("sha", "org.postgresql:postgresql:42.7.3"));
  }
}
