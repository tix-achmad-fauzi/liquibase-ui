package io.github.liquibaseui.app.presentation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One changeset row of the overview matrix. Cells keep the environment order they were given in
 * (rank order), unlike {@code Map.copyOf}.
 */
public record MatrixRowView(
    int executionIndex,
    String changesetKeyDisplay,
    Map<String, MatrixCellView> cellsByEnvironment
) {

  public MatrixRowView {
    if (executionIndex < 0) {
      throw new IllegalArgumentException("executionIndex must be >= 0");
    }
    changesetKeyDisplay = Texts.required(changesetKeyDisplay, "changesetKeyDisplay");
    Objects.requireNonNull(cellsByEnvironment, "cellsByEnvironment is required");
    Map<String, MatrixCellView> copy = new LinkedHashMap<>();
    cellsByEnvironment.forEach((environment, cell) -> copy.put(
        Objects.requireNonNull(environment, "environment is required"),
        Objects.requireNonNull(cell, "cell is required")
    ));
    cellsByEnvironment = Collections.unmodifiableMap(copy);
  }

  public Optional<MatrixCellView> cell(String environmentName) {
    return Optional.ofNullable(cellsByEnvironment.get(environmentName));
  }
}
