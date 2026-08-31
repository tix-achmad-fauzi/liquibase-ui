package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.Optional;

public record ConnectionEndpoint(String host, int port, String database, String jdbcUrlOverride, String connectionString) {

  public ConnectionEndpoint(String host, int port, String database, String jdbcUrlOverride) {
    this(host, port, database, jdbcUrlOverride, null);
  }

  public static ConnectionEndpoint mongo(String connectionString, String database) {
    return new ConnectionEndpoint(null, 0, database, null, connectionString);
  }

  public ConnectionEndpoint {
    connectionString = optionalNormalized(connectionString);
    database = normalized(database, "database");
    jdbcUrlOverride = optionalNormalized(jdbcUrlOverride);

    if (connectionString == null) {
      host = optionalNormalized(host);
      if (host == null) {
        if (port != 0) {
          throw new IllegalArgumentException("port must be 0 when host is omitted");
        }
        if (jdbcUrlOverride == null) {
          throw new IllegalArgumentException("jdbcUrlOverride is required when host is omitted");
        }
      } else if (port < 1 || port > 65_535) {
        throw new IllegalArgumentException("port must be between 1 and 65535");
      }
    } else {
      host = optionalNormalized(host);
      if (port != 0 && (port < 1 || port > 65_535)) {
        throw new IllegalArgumentException("port must be 0 or between 1 and 65535");
      }
    }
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

  public Optional<String> connectionStringOptional() {
    return Optional.ofNullable(connectionString);
  }

  public boolean supportsJdbc() {
    return connectionString == null;
  }

  public boolean hasNetworkCoordinates() {
    return host != null && !host.isBlank() && port > 0;
  }
}
