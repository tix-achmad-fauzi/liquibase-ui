package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.Optional;

public record DatabaseConnection(
    ConnectionId id,
    String name,
    EnvironmentId environmentId,
    LogicalDatabaseId logicalDatabaseId,
    EngineType engine,
    ConnectionEndpoint endpoint,
    String username,
    CredentialId credentialRef,
    ArtifactId artifactRef,
    ArtifactBundleRef artifactBundleRef
) {

  public DatabaseConnection(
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
    this(id, name, environmentId, logicalDatabaseId, engine, endpoint, username, credentialRef, artifactRef, null);
  }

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
    if (engine.supportsJdbc() && !endpoint.supportsJdbc()) {
      throw new IllegalArgumentException("JDBC engines must not define a non-JDBC connection string endpoint");
    }
    if (!engine.supportsJdbc() && endpoint.supportsJdbc()) {
      throw new IllegalArgumentException("Non-JDBC engines must define a connection string endpoint");
    }
    if (!engine.supportsJdbc()) {
      Objects.requireNonNull(artifactBundleRef, "artifact bundle ref is required for non-JDBC engines");
    } else if (artifactBundleRef != null) {
      throw new IllegalArgumentException("artifact bundle ref is only supported for non-JDBC engines");
    }
  }

  private static String normalizedUsername(String value) {
    Objects.requireNonNull(value, "username is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException("username must not be empty");
    }
    return normalized;
  }

  public Optional<ArtifactBundleRef> artifactBundleRefOptional() {
    return Optional.ofNullable(artifactBundleRef);
  }
}
