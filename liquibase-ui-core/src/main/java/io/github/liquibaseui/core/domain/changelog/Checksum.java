package io.github.liquibaseui.core.domain.changelog;

import java.util.Objects;

public record Checksum(String algorithm, String value) {

  public Checksum {
    algorithm = normalized(algorithm, "algorithm");
    value = normalized(value, "value");
  }

  private static String normalized(String input, String field) {
    Objects.requireNonNull(input, field + " is required");
    String normalized = input.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(field + " must not be empty");
    }
    return normalized;
  }
}
