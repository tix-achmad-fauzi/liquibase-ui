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
    ArtifactBundleRef artifactBundleRef,
    SshTunnelProfile sshTunnelProfile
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
      ArtifactId artifactRef,
      ArtifactBundleRef artifactBundleRef
  ) {
    this(id, name, environmentId, logicalDatabaseId, engine, endpoint, username, credentialRef, artifactRef, artifactBundleRef, null);
  }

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
    this(id, name, environmentId, logicalDatabaseId, engine, endpoint, username, credentialRef, artifactRef, null, null);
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
    EngineCapabilities capabilities = engine.capabilities();
    if (capabilities.supportsJdbc() && !endpoint.supportsJdbc()) {
      throw new IllegalArgumentException("JDBC engines must not define a non-JDBC connection string endpoint");
    }
    if (!capabilities.supportsJdbc() && endpoint.supportsJdbc()) {
      throw new IllegalArgumentException("Non-JDBC engines must define a connection string endpoint");
    }
    if (capabilities.requiresHostAndPort() && !endpoint.hasNetworkCoordinates()) {
      throw new IllegalArgumentException("Host/port JDBC engines require host and port endpoint values");
    }
    if (!capabilities.supportsJdbc()) {
      Objects.requireNonNull(artifactBundleRef, "artifact bundle ref is required for non-JDBC engines");
    } else if (artifactBundleRef != null) {
      throw new IllegalArgumentException("artifact bundle ref is only supported for non-JDBC engines");
    }
    if (sshTunnelProfile != null && !capabilities.supportsSshTunnel()) {
      throw new IllegalArgumentException("ssh tunnel profile is not supported for this engine");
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

  public Optional<SshTunnelProfile> sshTunnelProfileOptional() {
    return Optional.ofNullable(sshTunnelProfile);
  }

  public record SshTunnelProfile(
      String sshHost,
      int sshPort,
      String sshUser,
      String privateKeyPath,
      String remoteHost,
      int remotePort,
      Integer localPort
  ) {
    public SshTunnelProfile {
      sshHost = normalizedRequired(sshHost, "sshHost");
      sshUser = normalizedRequired(sshUser, "sshUser");
      privateKeyPath = normalizedOptional(privateKeyPath);
      remoteHost = normalizedRequired(remoteHost, "remoteHost");
      if (sshPort < 1 || sshPort > 65_535) {
        throw new IllegalArgumentException("sshPort must be between 1 and 65535");
      }
      if (remotePort < 1 || remotePort > 65_535) {
        throw new IllegalArgumentException("remotePort must be between 1 and 65535");
      }
      if (localPort != null && (localPort < 1 || localPort > 65_535)) {
        throw new IllegalArgumentException("localPort must be between 1 and 65535 when provided");
      }
    }

    private static String normalizedRequired(String value, String fieldName) {
      Objects.requireNonNull(value, fieldName + " is required");
      String normalized = value.trim();
      if (normalized.isEmpty()) {
        throw new IllegalArgumentException(fieldName + " must not be empty");
      }
      return normalized;
    }

    private static String normalizedOptional(String value) {
      if (value == null) {
        return null;
      }
      String normalized = value.trim();
      return normalized.isEmpty() ? null : normalized;
    }
  }
}
