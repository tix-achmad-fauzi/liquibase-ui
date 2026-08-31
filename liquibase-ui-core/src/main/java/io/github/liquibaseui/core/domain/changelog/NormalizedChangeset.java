package io.github.liquibaseui.core.domain.changelog;

import java.util.Objects;
import java.util.Set;

public record NormalizedChangeset(
    int executionIndex,
    ChangesetKey key,
    Checksum checksum,
    Set<String> contexts,
    Set<String> labels,
    boolean rollbackAvailable,
    String changeType,
    boolean extensionChangeType
) {

  public NormalizedChangeset(
      int executionIndex,
      ChangesetKey key,
      Checksum checksum,
      Set<String> contexts,
      Set<String> labels,
      boolean rollbackAvailable
  ) {
    this(executionIndex, key, checksum, contexts, labels, rollbackAvailable, "unknown", false);
  }

  public NormalizedChangeset {
    if (executionIndex < 0) {
      throw new IllegalArgumentException("execution index must be >= 0");
    }
    Objects.requireNonNull(key, "changeset key is required");
    Objects.requireNonNull(checksum, "checksum is required");
    contexts = Set.copyOf(Objects.requireNonNull(contexts, "contexts are required"));
    labels = Set.copyOf(Objects.requireNonNull(labels, "labels are required"));
    changeType = normalized(changeType, "changeType");
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    return normalized.isEmpty() ? "unknown" : normalized;
  }
}
