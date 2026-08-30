package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.Optional;

public record ConnectionEndpoint(String host, int port, String database, String jdbcUrlOverride) {

  public ConnectionEndpoint {
    host = normalized(host, "host");
    if (port < 1 || port > 65_535) {
      throw new IllegalArgumentException("port must be between 1 and 65535");
    }
    database = normalized(database, "database");
    jdbcUrlOverride = optionalNormalized(jdbcUrlOverride);
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }

  private static String optionalNormalized(String value) {
    if (value == null) {
      return null;
    }
    String normalized = value.trim();
    return normalized.isEmpty() ? null : normalized;
  }

  public Optional<String> jdbcUrlOverrideOptional() {
    return Optional.ofNullable(jdbcUrlOverride);
  }
}
