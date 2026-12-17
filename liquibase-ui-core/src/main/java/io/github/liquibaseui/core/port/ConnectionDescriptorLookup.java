package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Finds the descriptor of a connection that is open in some project on this server
 * (docs/v7/TECH.md §9.1). The engine runtime uses it to turn a {@link ConnectionId} into the
 * project root, the connection settings and the changelog roots of its logical database (paths
 * relative to the project root).
 */
public interface ConnectionDescriptorLookup {

  /**
   * @return the connection, or empty when no open project contains it
   * @throws io.github.liquibaseui.core.error.CoreException {@code VALIDATION_FAILED} when the id is
   *     open in more than one project root, because choosing one could run the wrong changelog, or
   *     when its logical database is missing from the project
   */
  Optional<ResolvedConnection> resolve(ConnectionId connectionId);

  record ResolvedConnection(Path projectRoot, DatabaseConnection connection, ChangelogRoots changelogs) {

    public ResolvedConnection {
      Objects.requireNonNull(projectRoot, "projectRoot is required");
      Objects.requireNonNull(connection, "connection is required");
      Objects.requireNonNull(changelogs, "changelogs is required");
    }
  }
}
