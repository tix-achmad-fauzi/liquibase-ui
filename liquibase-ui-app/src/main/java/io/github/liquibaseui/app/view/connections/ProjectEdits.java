package io.github.liquibaseui.app.view.connections;

import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Pure edits of a {@link Project} snapshot: add or replace one connection, the environment list or
 * one logical database. The domain records validate the result; their rule violations become
 * {@code VALIDATION_FAILED}, so the view shows a translated message instead of the raw text.
 */
final class ProjectEdits {

  private ProjectEdits() {
  }

  static Project withConnection(Project project, DatabaseConnection connection) {
    return copy(project, project.environments(), project.logicalDatabases(),
        upsert(project.connections(), connection, DatabaseConnection::id));
  }

  static Project withEnvironments(Project project, List<Environment> environments) {
    return copy(project, environments, project.logicalDatabases(), project.connections());
  }

  static Project withLogicalDatabase(Project project, LogicalDatabase logicalDatabase) {
    return copy(project, project.environments(),
        upsert(project.logicalDatabases(), logicalDatabase, LogicalDatabase::id), project.connections());
  }

  /** Runs a domain constructor, turning its argument checks into {@code VALIDATION_FAILED}. */
  static <T> T validated(Supplier<T> construction) {
    try {
      return construction.get();
    } catch (IllegalArgumentException | NullPointerException exception) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, exception.getMessage(), exception);
    }
  }

  private static Project copy(
      Project project,
      List<Environment> environments,
      List<LogicalDatabase> logicalDatabases,
      List<DatabaseConnection> connections
  ) {
    Objects.requireNonNull(project, "project is required");
    return validated(() -> new Project(
        project.id(),
        project.name(),
        project.descriptorVersion(),
        project.rootPath(),
        environments,
        logicalDatabases,
        connections
    ));
  }

  private static <T, K> List<T> upsert(List<T> items, T item, Function<T, K> id) {
    Objects.requireNonNull(item, "item is required");
    List<T> result = new ArrayList<>(items);
    K key = id.apply(item);
    for (int index = 0; index < result.size(); index++) {
      if (id.apply(result.get(index)).equals(key)) {
        result.set(index, item);
        return result;
      }
    }
    result.add(item);
    return result;
  }
}
