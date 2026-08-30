package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class EnvironmentService {

  public List<Environment> orderedByRank(Project project) {
    Objects.requireNonNull(project, "project is required");
    return project.environments().stream()
        .sorted(Comparator.comparingInt(value -> value.rank().value()))
        .toList();
  }

  public Optional<Environment> predecessor(Project project, EnvironmentId targetEnvironmentId) {
    Objects.requireNonNull(targetEnvironmentId, "targetEnvironmentId is required");
    Environment target = findRequired(project, targetEnvironmentId);
    return orderedByRank(project).stream()
        .filter(value -> value.rank().value() < target.rank().value())
        .max(Comparator.comparingInt(value -> value.rank().value()));
  }

  public boolean reorderAffectsPromotionHistory(List<Environment> current, List<Environment> proposed) {
    Objects.requireNonNull(current, "current environments are required");
    Objects.requireNonNull(proposed, "proposed environments are required");

    List<EnvironmentId> currentOrder = current.stream()
        .sorted(Comparator.comparingInt(value -> value.rank().value()))
        .map(Environment::id)
        .toList();
    List<EnvironmentId> proposedOrder = proposed.stream()
        .sorted(Comparator.comparingInt(value -> value.rank().value()))
        .map(Environment::id)
        .toList();
    return !currentOrder.equals(proposedOrder);
  }

  public void assertConnectionCanBeAdded(Project project) {
    Objects.requireNonNull(project, "project is required");
    if (project.environments().isEmpty()) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "At least one environment is required before adding connections");
    }
  }

  private static Environment findRequired(Project project, EnvironmentId environmentId) {
    Objects.requireNonNull(project, "project is required");
    return project.environments().stream()
        .filter(value -> value.id().equals(environmentId))
        .findFirst()
        .orElseThrow(() -> new CoreException(
            ErrorCode.VALIDATION_FAILED,
            "Environment not found: " + environmentId.value()
        ));
  }
}
