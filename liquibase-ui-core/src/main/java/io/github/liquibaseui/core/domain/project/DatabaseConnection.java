package io.github.liquibaseui.core.domain.project;

import java.util.Objects;

public record DatabaseConnection(
    ConnectionId id,
    String name,
    EnvironmentId environmentId,
    LogicalDatabaseId logicalDatabaseId,
    EngineType engine,
    ConnectionEndpoint endpoint,
    String username,
    CredentialId credentialRef,
    ArtifactId artifactRef
) {

  public DatabaseConnection {
    Objects.requireNonNull(id, "connection id is required");
    name = Environment.normalizedName(name);
    Objects.requireNonNull(environmentId, "environment id is required");
    Objects.requireNonNull(logicalDatabaseId, "logical database id is required");
    Objects.requireNonNull(engine, "engine is required");
    Objects.requireNonNull(endpoint, "endpoint is required");
    username = normalizedUsername(username);
    Objects.requireNonNull(credentialRef, "credential ref is required");
    Objects.requireNonNull(artifactRef, "artifact ref is required");
  }

  private static String normalizedUsername(String value) {
    Objects.requireNonNull(value, "username is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException("username must not be empty");
    }
    return normalized;
  }
}
