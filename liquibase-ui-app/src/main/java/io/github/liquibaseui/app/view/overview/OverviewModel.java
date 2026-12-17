package io.github.liquibaseui.app.view.overview;

import io.github.liquibaseui.app.presentation.MatrixRowView;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import java.util.List;
import java.util.Optional;

/**
 * Everything the Overview shows for one logical database: changesets in changelog order, what each
 * environment (in rank order) reported, and the matrix rows. A row's {@code executionIndex} is the
 * changeset's position, so {@link #changeset} finds the changeset behind a row.
 */
record OverviewModel(
    LogicalDatabase logicalDatabase,
    List<NormalizedChangeset> changesets,
    List<EnvironmentStatus> environments,
    List<MatrixRowView> rows
) {

  OverviewModel {
    changesets = List.copyOf(changesets);
    environments = List.copyOf(environments);
    rows = List.copyOf(rows);
  }

  Optional<NormalizedChangeset> changeset(MatrixRowView row) {
    return changesets.stream().filter(changeset -> changeset.executionIndex() == row.executionIndex()).findFirst();
  }

  Optional<EnvironmentStatus> environment(String name) {
    return environments.stream().filter(status -> status.environment().name().equals(name)).findFirst();
  }
}
