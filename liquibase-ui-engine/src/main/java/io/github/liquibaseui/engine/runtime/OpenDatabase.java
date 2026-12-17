package io.github.liquibaseui.engine.runtime;

import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import java.nio.file.Path;
import java.util.Objects;
import liquibase.database.Database;

/**
 * A Liquibase {@link Database} open for one operation, with the project root and the changelog
 * roots (relative to it) of the connection's logical database. Valid only inside {@link LiquibaseConnectionRuntime#withDatabase}; the runtime
 * closes it afterwards.
 */
public record OpenDatabase(
    Path projectRoot,
    DatabaseConnection connection,
    ChangelogRoots changelogs,
    Database database
) {

  public OpenDatabase {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(connection, "connection is required");
    Objects.requireNonNull(changelogs, "changelogs is required");
    Objects.requireNonNull(database, "database is required");
  }
}
