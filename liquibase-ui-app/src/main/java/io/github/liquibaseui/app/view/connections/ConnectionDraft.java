package io.github.liquibaseui.app.view.connections;

import io.github.liquibaseui.core.domain.project.ArtifactBundleRef;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.DatabaseConnection.SshTunnelProfile;
import io.github.liquibaseui.core.domain.project.EngineCapabilities;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Mutable form bean for one connection (Binder, buffered mode). It holds every field of every form
 * variant; {@link #toConnection()} keeps only those the engine's {@link EngineCapabilities} use.
 * The password is not part of the draft: it never travels back to the browser.
 */
final class ConnectionDraft extends TunnelDraft {

  private final ConnectionId id;
  private final CredentialId credentialRef;
  private final boolean persisted;

  private String name;
  private EnvironmentId environmentId;
  private LogicalDatabaseId logicalDatabaseId;
  private EngineType engineType;
  private String host;
  private Integer port;
  private String database;
  private String urlOverride;
  private String connectionString;
  private String username;
  private ArtifactId driver;
  private String extensionSha;
  private Set<String> dependencyShas = new LinkedHashSet<>();

  private ConnectionDraft(ConnectionId id, CredentialId credentialRef, boolean persisted) {
    this.id = id;
    this.credentialRef = credentialRef;
    this.persisted = persisted;
  }

  /** A new connection with fresh ids; the vault entry is created when a password is saved. */
  static ConnectionDraft blank(EnvironmentId environmentId, LogicalDatabaseId logicalDatabaseId, EngineType engineType) {
    ConnectionDraft draft = new ConnectionDraft(ConnectionId.random(), CredentialId.random(), false);
    draft.environmentId = environmentId;
    draft.logicalDatabaseId = logicalDatabaseId;
    draft.engineType = engineType;
    draft.port = engineType == null ? null : engineType.capabilities().defaultPort();
    return draft;
  }

  static ConnectionDraft of(DatabaseConnection connection) {
    ConnectionDraft draft = new ConnectionDraft(connection.id(), connection.credentialRef(), true);
    ConnectionEndpoint endpoint = connection.endpoint();
    draft.name = connection.name();
    draft.environmentId = connection.environmentId();
    draft.logicalDatabaseId = connection.logicalDatabaseId();
    draft.engineType = connection.engine();
    draft.host = endpoint.host();
    draft.port = endpoint.port() == 0 ? null : endpoint.port();
    draft.database = endpoint.database();
    draft.urlOverride = endpoint.jdbcUrlOverride();
    draft.connectionString = endpoint.connectionString();
    draft.username = connection.username();
    draft.driver = connection.artifactRef();
    connection.artifactBundleRefOptional().ifPresent(bundle -> {
      draft.extensionSha = bundle.extensionSha256();
      draft.dependencyShas = new LinkedHashSet<>(bundle.dependencySha256());
    });
    connection.sshTunnelProfileOptional().ifPresent(draft::loadTunnel);
    return draft;
  }

  /**
   * The connection this draft describes, built from the fields its engine's connection style uses.
   * Domain rule violations become {@code VALIDATION_FAILED}.
   */
  DatabaseConnection toConnection() {
    return ProjectEdits.validated(() -> {
      EngineCapabilities capabilities = engineType.capabilities();
      ConnectionEndpoint endpoint = switch (capabilities.connectionStyle()) {
        case JDBC_HOST_PORT -> new ConnectionEndpoint(host, port == null ? 0 : port, database, urlOverride);
        case JDBC_URL_ONLY -> new ConnectionEndpoint(null, 0, database, urlOverride);
        case CONNECTION_STRING -> ConnectionEndpoint.mongo(connectionString, database);
      };
      ArtifactBundleRef bundle = capabilities.supportsJdbc()
          ? null
          : new ArtifactBundleRef(extensionSha, List.copyOf(dependencyShas));
      SshTunnelProfile tunnel = toTunnel(capabilities.supportsSshTunnel());
      return new DatabaseConnection(id, name, environmentId, logicalDatabaseId, engineType, endpoint, username,
          credentialRef, driver, bundle, tunnel);
    });
  }

  ConnectionId id() {
    return id;
  }

  CredentialId credentialRef() {
    return credentialRef;
  }

  /** False for a connection that is not in the descriptor yet. */
  boolean persisted() {
    return persisted;
  }

  // ---- Binder accessors ----------------------------------------------------------------------

  String getName() {
    return name;
  }

  void setName(String name) {
    this.name = name;
  }

  EnvironmentId getEnvironmentId() {
    return environmentId;
  }

  void setEnvironmentId(EnvironmentId environmentId) {
    this.environmentId = environmentId;
  }

  LogicalDatabaseId getLogicalDatabaseId() {
    return logicalDatabaseId;
  }

  void setLogicalDatabaseId(LogicalDatabaseId logicalDatabaseId) {
    this.logicalDatabaseId = logicalDatabaseId;
  }

  EngineType getEngineType() {
    return engineType;
  }

  void setEngineType(EngineType engineType) {
    this.engineType = engineType;
  }

  String getHost() {
    return host;
  }

  void setHost(String host) {
    this.host = host;
  }

  Integer getPort() {
    return port;
  }

  void setPort(Integer port) {
    this.port = port;
  }

  String getDatabase() {
    return database;
  }

  void setDatabase(String database) {
    this.database = database;
  }

  String getUrlOverride() {
    return urlOverride;
  }

  void setUrlOverride(String urlOverride) {
    this.urlOverride = urlOverride;
  }

  String getConnectionString() {
    return connectionString;
  }

  void setConnectionString(String connectionString) {
    this.connectionString = connectionString;
  }

  String getUsername() {
    return username;
  }

  void setUsername(String username) {
    this.username = username;
  }

  ArtifactId getDriver() {
    return driver;
  }

  void setDriver(ArtifactId driver) {
    this.driver = driver;
  }

  String getExtensionSha() {
    return extensionSha;
  }

  void setExtensionSha(String extensionSha) {
    this.extensionSha = extensionSha;
  }

  Set<String> getDependencyShas() {
    return dependencyShas;
  }

  void setDependencyShas(Set<String> dependencyShas) {
    this.dependencyShas = dependencyShas == null ? new LinkedHashSet<>() : new LinkedHashSet<>(dependencyShas);
  }
}
