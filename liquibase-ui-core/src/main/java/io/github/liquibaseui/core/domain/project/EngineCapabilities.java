package io.github.liquibaseui.core.domain.project;

import java.util.Objects;

public record EngineCapabilities(
    ConnectionStyle connectionStyle,
    Integer defaultPort,
    boolean supportsSshTunnel
) {

  public EngineCapabilities {
    Objects.requireNonNull(connectionStyle, "connectionStyle is required");
    if (connectionStyle == ConnectionStyle.JDBC_HOST_PORT && (defaultPort == null || defaultPort < 1 || defaultPort > 65_535)) {
      throw new IllegalArgumentException("JDBC host/port engines require a default port between 1 and 65535");
    }
    if (connectionStyle != ConnectionStyle.JDBC_HOST_PORT && defaultPort != null && (defaultPort < 0 || defaultPort > 65_535)) {
      throw new IllegalArgumentException("defaultPort must be null or between 0 and 65535");
    }
  }

  public boolean supportsJdbc() {
    return connectionStyle != ConnectionStyle.CONNECTION_STRING;
  }

  public boolean requiresHostAndPort() {
    return connectionStyle == ConnectionStyle.JDBC_HOST_PORT;
  }

  public enum ConnectionStyle {
    JDBC_HOST_PORT,
    JDBC_URL_ONLY,
    CONNECTION_STRING
  }
}
