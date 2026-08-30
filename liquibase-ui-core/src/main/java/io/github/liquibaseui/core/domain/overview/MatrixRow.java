package io.github.liquibaseui.core.domain.overview;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import java.util.Map;
import java.util.Objects;

public record MatrixRow(
    int executionIndex,
    ChangesetKey changesetKey,
    Map<String, MatrixCell> cellsByEnvironment
) {

  public MatrixRow {
    if (executionIndex < 0) {
      throw new IllegalArgumentException("executionIndex must be >= 0");
    }
    Objects.requireNonNull(changesetKey, "changesetKey is required");
    cellsByEnvironment = Map.copyOf(Objects.requireNonNull(cellsByEnvironment, "cellsByEnvironment is required"));
  }
}
