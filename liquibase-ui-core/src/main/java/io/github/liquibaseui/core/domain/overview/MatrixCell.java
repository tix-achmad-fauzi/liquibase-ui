package io.github.liquibaseui.core.domain.overview;

import java.util.Objects;

public record MatrixCell(
    String state,
    String description
) {

  public MatrixCell {
    state = normalized(state, "state");
    description = normalized(description, "description");
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }
}
