package io.github.liquibaseui.app.session;

import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.VaadinSessionScope;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import jakarta.annotation.PreDestroy;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The open project of one browser session (docs/v7/TECH.md §7.1): each Vaadin session has its own
 * instance, so two users can work on different projects at the same time (AC10).
 *
 * <p>Holds the project, its real root, the selected logical database and the selected connection.
 * While a project is open it is registered with the server-wide {@link OpenProjectRegistry} under
 * this session's owner id, so the engine runtime can resolve its connections. The registration is
 * released when the project is closed or replaced, and when the Vaadin session is destroyed (the
 * session scope runs {@link #destroy()} from its {@code SessionDestroyListener}).
 *
 * <p>Methods are synchronized: background tasks may read while the UI thread writes.
 */
@SpringComponent
@VaadinSessionScope
public class ProjectSession {

  private final OpenProjectRegistry registry;
  private final String ownerId = "session-" + UUID.randomUUID();

  private Project project;
  private Path root;
  private LogicalDatabaseId selectedLogicalDatabase;
  private ConnectionId selectedConnection;

  public ProjectSession(OpenProjectRegistry registry) {
    this.registry = Objects.requireNonNull(registry, "registry is required");
  }

  /**
   * Opens {@code project} at its real {@code root}, replacing any project open in this session, and
   * selects its first logical database. The snapshot carries {@code root} as its root path, so the
   * engine resolves changelogs against the folder the user picked.
   */
  public synchronized void open(Project project, Path root) {
    Objects.requireNonNull(project, "project is required");
    Objects.requireNonNull(root, "root is required");
    Project rooted = withRoot(project, root);
    Path previous = this.root;
    registry.register(ownerId, rooted);
    if (previous != null && !normalized(previous).equals(normalized(root))) {
      registry.release(ownerId, previous);
    }
    this.project = rooted;
    this.root = root;
    this.selectedLogicalDatabase = rooted.logicalDatabases().stream()
        .findFirst()
        .map(LogicalDatabase::id)
        .orElse(null);
    this.selectedConnection = null;
  }

  /**
   * Replaces the open project's snapshot (for example after its descriptor was saved), keeping the
   * root and every selection that still exists in the new snapshot.
   */
  public synchronized void update(Project project) {
    Objects.requireNonNull(project, "project is required");
    if (this.project == null) {
      throw new IllegalStateException("No project is open");
    }
    Project rooted = withRoot(project, root);
    registry.register(ownerId, rooted);
    this.project = rooted;
    if (selectedLogicalDatabase == null || findLogicalDatabase(selectedLogicalDatabase).isEmpty()) {
      selectedLogicalDatabase = rooted.logicalDatabases().stream().findFirst().map(LogicalDatabase::id).orElse(null);
    }
    if (selectedConnection != null && selectedConnection().isEmpty()) {
      selectedConnection = null;
    }
  }

  public synchronized void close() {
    if (root != null) {
      registry.release(ownerId, root);
    }
    project = null;
    root = null;
    selectedLogicalDatabase = null;
    selectedConnection = null;
  }

  public synchronized boolean isProjectOpen() {
    return project != null;
  }

  public synchronized Optional<Project> project() {
    return Optional.ofNullable(project);
  }

  public synchronized Optional<Path> root() {
    return Optional.ofNullable(root);
  }

  public synchronized Optional<LogicalDatabase> selectedLogicalDatabase() {
    if (project == null || selectedLogicalDatabase == null) {
      return Optional.empty();
    }
    return findLogicalDatabase(selectedLogicalDatabase);
  }

  /**
   * Selects one of the open project's logical databases. A selected connection of another logical
   * database is cleared.
   */
  public synchronized void selectLogicalDatabase(LogicalDatabaseId id) {
    Objects.requireNonNull(id, "id is required");
    if (project == null || findLogicalDatabase(id).isEmpty()) {
      throw new IllegalArgumentException("Logical database is not part of the open project: " + id);
    }
    selectedLogicalDatabase = id;
    if (selectedConnection().filter(connection -> !connection.logicalDatabaseId().equals(id)).isPresent()) {
      selectedConnection = null;
    }
  }

  public synchronized Optional<DatabaseConnection> selectedConnection() {
    if (project == null || selectedConnection == null) {
      return Optional.empty();
    }
    return findConnection(selectedConnection);
  }

  /** Selects one of the open project's connections and its logical database. */
  public synchronized void selectConnection(ConnectionId id) {
    Objects.requireNonNull(id, "id is required");
    DatabaseConnection connection = project == null ? null : findConnection(id).orElse(null);
    if (connection == null) {
      throw new IllegalArgumentException("Connection is not part of the open project: " + id);
    }
    selectedConnection = id;
    selectedLogicalDatabase = connection.logicalDatabaseId();
  }

  /** Releases this session's registrations; called by the session scope when the session ends. */
  @PreDestroy
  public synchronized void destroy() {
    registry.releaseAll(ownerId);
    project = null;
    root = null;
    selectedLogicalDatabase = null;
    selectedConnection = null;
  }

  private Optional<LogicalDatabase> findLogicalDatabase(LogicalDatabaseId id) {
    return project.logicalDatabases().stream().filter(database -> database.id().equals(id)).findFirst();
  }

  private Optional<DatabaseConnection> findConnection(ConnectionId id) {
    return project.connections().stream().filter(connection -> connection.id().equals(id)).findFirst();
  }

  private static Project withRoot(Project project, Path root) {
    return new Project(
        project.id(),
        project.name(),
        project.descriptorVersion(),
        root,
        project.environments(),
        project.logicalDatabases(),
        project.connections()
    );
  }

  private static Path normalized(Path path) {
    return path.toAbsolutePath().normalize();
  }
}
