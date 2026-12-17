package io.github.liquibaseui.app.view.datafixes;

import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.EnvironmentService;
import java.util.Comparator;
import java.util.List;

/** Which connections Data fixes can target, and whether one is protected. Vaadin-free, not blocking. */
final class DataFixTargets {

  private DataFixTargets() {
  }

  /** The logical database's connections ordered by their environment's rank. */
  static List<DatabaseConnection> byRank(
      EnvironmentService environmentService, Project project, LogicalDatabase logicalDatabase) {
    List<Environment> ranked = environmentService.orderedByRank(project);
    return project.connections().stream()
        .filter(connection -> connection.logicalDatabaseId().equals(logicalDatabase.id()))
        .sorted(Comparator.comparingInt(connection -> rankIndex(ranked, connection)))
        .toList();
  }

  static boolean isProtected(Project project, DatabaseConnection connection) {
    return project.environments().stream()
        .filter(environment -> environment.id().equals(connection.environmentId()))
        .findFirst()
        .map(Environment::protectedEnvironment)
        .orElse(false);
  }

  private static int rankIndex(List<Environment> ranked, DatabaseConnection connection) {
    for (int index = 0; index < ranked.size(); index++) {
      if (ranked.get(index).id().equals(connection.environmentId())) {
        return index;
      }
    }
    return Integer.MAX_VALUE;
  }
}
