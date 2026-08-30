package io.github.liquibaseui.core.domain.project;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record Project(
    ProjectId id,
    String name,
    int descriptorVersion,
    Path rootPath,
    List<Environment> environments,
    List<LogicalDatabase> logicalDatabases,
    List<DatabaseConnection> connections
) {

  public Project {
    Objects.requireNonNull(id, "project id is required");
    name = Environment.normalizedName(name);
    if (descriptorVersion < 1) {
      throw new IllegalArgumentException("descriptor version must be >= 1");
    }
    Objects.requireNonNull(rootPath, "root path is required");
    environments = List.copyOf(Objects.requireNonNull(environments, "environments are required"));
    logicalDatabases = List.copyOf(Objects.requireNonNull(logicalDatabases, "logical databases are required"));
    connections = List.copyOf(Objects.requireNonNull(connections, "connections are required"));

    if (environments.isEmpty()) {
      throw new IllegalArgumentException("at least one environment is required");
    }

    validateUniqueEnvironmentRanks(environments);
  }

  private static void validateUniqueEnvironmentRanks(List<Environment> environments) {
    Set<Integer> ranks = new HashSet<>();
    for (Environment environment : environments) {
      if (!ranks.add(environment.rank().value())) {
        throw new IllegalArgumentException("environment rank must be unique");
      }
    }
  }

  public Optional<Environment> findEnvironment(EnvironmentId environmentId) {
    Objects.requireNonNull(environmentId, "environmentId is required");
    return environments.stream()
        .filter(value -> value.id().equals(environmentId))
        .findFirst();
  }
}
