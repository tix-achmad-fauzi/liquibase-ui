package io.github.liquibaseui.app.view.drivers;

import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Project;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The Maven coordinates of the drivers the open project's connections point at but the last scan did
 * not load: no driver JAR with the same SHA-256, or one that is invalid. Read-only; it only compares
 * the project descriptor with the scan result.
 */
final class MissingDrivers {

  private MissingDrivers() {
  }

  static List<String> coordinates(Project project, List<DriverRow> scanned) {
    if (project == null) {
      return List.of();
    }
    Set<String> loaded = scanned.stream()
        .filter(row -> row.kind() == DriverRow.Kind.DRIVER && row.status() != DriverRow.Status.INVALID)
        .map(DriverRow::sha256)
        .collect(Collectors.toSet());
    return project.connections().stream()
        .map(DatabaseConnection::artifactRef)
        .filter(artifact -> !loaded.contains(artifact.sha256()))
        .map(artifact -> artifact.mavenCoordinates())
        .distinct()
        .sorted()
        .toList();
  }
}
