package io.github.liquibaseui.core.domain.changelog;

import java.util.Objects;
import java.util.Set;

public record NormalizedChangeset(
    int executionIndex,
    ChangesetKey key,
    Checksum checksum,
    Set<String> contexts,
    Set<String> labels,
    boolean rollbackAvailable
) {

  public NormalizedChangeset {
    if (executionIndex < 0) {
      throw new IllegalArgumentException("execution index must be >= 0");
    }
    Objects.requireNonNull(key, "changeset key is required");
    Objects.requireNonNull(checksum, "checksum is required");
    contexts = Set.copyOf(Objects.requireNonNull(contexts, "contexts are required"));
    labels = Set.copyOf(Objects.requireNonNull(labels, "labels are required"));
  }
}
