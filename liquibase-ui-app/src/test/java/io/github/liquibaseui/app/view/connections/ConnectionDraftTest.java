package io.github.liquibaseui.app.view.connections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConnectionDraftTest {

  private static final ArtifactId DRIVER = new ArtifactId("a".repeat(64), "local:file:pg.jar");

  @Test
  void hostPortEngine_keepsHostAndTunnel_andRoundTrips() {
    ConnectionDraft draft = ConnectionDraft.blank(EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL);
    draft.setName("orders@dev");
    draft.setHost("db.internal");
    draft.setDatabase("orders");
    draft.setUsername("app");
    draft.setDriver(DRIVER);
    draft.setConnectionString("ignored for JDBC");
    draft.setTunnelEnabled(true);
    draft.setSshHost("bastion");
    draft.setSshUser("ops");
    draft.setRemoteHost("db.internal");
    draft.setRemotePort(5432);

    DatabaseConnection connection = draft.toConnection();

    assertThat(draft.getPort()).as("default port of the engine").isEqualTo(5432);
    assertThat(connection.endpoint().host()).isEqualTo("db.internal");
    assertThat(connection.endpoint().connectionString()).isNull();
    assertThat(connection.artifactBundleRefOptional()).isEmpty();
    assertThat(connection.sshTunnelProfileOptional().orElseThrow().sshPort()).isEqualTo(22);
    assertThat(draft.persisted()).isFalse();

    ConnectionDraft reread = ConnectionDraft.of(connection);
    assertThat(reread.persisted()).isTrue();
    assertThat(reread.toConnection()).isEqualTo(connection);
  }

  @Test
  void urlOnlyEngine_dropsHostAndTunnel() {
    ConnectionDraft draft = ConnectionDraft.blank(EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.SQLITE);
    draft.setName("local");
    draft.setHost("leftover");
    draft.setDatabase("main");
    draft.setUrlOverride("jdbc:sqlite:app.db");
    draft.setUsername("app");
    draft.setDriver(DRIVER);
    draft.setTunnelEnabled(true);

    DatabaseConnection connection = draft.toConnection();

    assertThat(connection.endpoint().host()).isNull();
    assertThat(connection.endpoint().jdbcUrlOverride()).isEqualTo("jdbc:sqlite:app.db");
    assertThat(connection.sshTunnelProfileOptional()).as("SQLite does not support tunnels").isEmpty();
  }

  @Test
  void connectionStringEngine_buildsTheExtensionBundle() {
    ConnectionDraft draft = ConnectionDraft.blank(EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.MONGODB);
    draft.setName("billing@prod");
    draft.setConnectionString("mongodb://mongo:27017");
    draft.setDatabase("billing");
    draft.setUsername("app");
    draft.setDriver(DRIVER);
    draft.setExtensionSha("b".repeat(64));
    draft.setDependencyShas(Set.of("c".repeat(64)));

    DatabaseConnection connection = draft.toConnection();

    assertThat(connection.endpoint().connectionString()).isEqualTo("mongodb://mongo:27017");
    assertThat(connection.artifactBundleRefOptional().orElseThrow().extensionSha256()).isEqualTo("b".repeat(64));
    assertThat(connection.artifactBundleRefOptional().orElseThrow().dependencySha256()).containsExactly("c".repeat(64));
  }

  @Test
  void domainRuleViolation_isValidationFailed() {
    ConnectionDraft draft = ConnectionDraft.blank(EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL);
    draft.setName("x");
    draft.setDatabase("orders");
    draft.setUsername("app");
    draft.setDriver(DRIVER);

    assertThatThrownBy(draft::toConnection)
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }
}
