package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.port.ConnectionTester;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.SecretStore;
import java.util.Objects;
import java.util.Optional;

public class ConnectionService {

  private final ArtifactRegistry artifactRegistry;
  private final SecretStore secretStore;
  private final ConnectionTester connectionTester;

  public ConnectionService(
      ArtifactRegistry artifactRegistry,
      SecretStore secretStore,
      ConnectionTester connectionTester
  ) {
    this.artifactRegistry = Objects.requireNonNull(artifactRegistry, "artifactRegistry is required");
    this.secretStore = Objects.requireNonNull(secretStore, "secretStore is required");
    this.connectionTester = Objects.requireNonNull(connectionTester, "connectionTester is required");
  }

  public boolean hasDriver(ArtifactId artifactId) {
    return artifactRegistry.findById(artifactId).isPresent();
  }

  public Optional<char[]> resolveCredential(io.github.liquibaseui.core.domain.project.CredentialId credentialId) {
    return secretStore.get(credentialId);
  }

  public ConnectionId requireConnection(ConnectionId connectionId) {
    return Objects.requireNonNull(connectionId, "connectionId is required");
  }

  public ConnectionTester.ConnectionTestResult testConnection(DatabaseConnection connection, char[] password) {
    Objects.requireNonNull(connection, "connection is required");
    return connectionTester.test(connection, password);
  }
}
