package io.github.liquibaseui.core.domain.overview;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record MatrixSnapshot(
    String logicalDatabaseId,
    Instant generatedAt,
    List<MatrixRow> rows
) {

  public MatrixSnapshot {
    Objects.requireNonNull(logicalDatabaseId, "logicalDatabaseId is required");
    Objects.requireNonNull(generatedAt, "generatedAt is required");
    rows = List.copyOf(Objects.requireNonNull(rows, "rows are required"));
  }
}
