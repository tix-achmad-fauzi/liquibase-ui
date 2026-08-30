package io.github.liquibaseui.core.domain.project;

import java.util.Objects;

public record Environment(EnvironmentId id, String name, EnvironmentRank rank, boolean protectedEnvironment) {

  public Environment {
    Objects.requireNonNull(id, "environment id is required");
    name = normalizedName(name);
    Objects.requireNonNull(rank, "environment rank is required");
  }

  static String normalizedName(String value) {
    Objects.requireNonNull(value, "name is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException("name must not be empty");
    }
    if (normalized.codePointCount(0, normalized.length()) > 100) {
      throw new IllegalArgumentException("name must be <= 100 Unicode code points");
    }
    return normalized;
  }
}
