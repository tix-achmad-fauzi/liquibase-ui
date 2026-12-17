package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.AuditRepository;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditServiceTest {

  @Test
  void exportCsv_whenMessageStartsWithFormulaPrefix_escapesCell() {
    AuditService service = service(new InMemoryAuditRepository());
    AuditRepository.AuditEvent event = new AuditRepository.AuditEvent(
        OperationId.random(),
        ConnectionId.random(),
        "OPERATION_FAILED",
        false,
        "=cmd|' /C calc'!A0 token=abc",
        Instant.parse("2026-08-30T12:00:00Z"),
        "tester"
    );

    String csv = service.exportCsv(List.of(event));

    assertThat(csv).contains("\"'=cmd|' /C calc'!A0 token=***\"");
  }

  @Test
  void exportJson_whenEventProvided_outputsUtcIsoTimestamp() {
    AuditService service = service(new InMemoryAuditRepository());
    AuditRepository.AuditEvent event = new AuditRepository.AuditEvent(
        OperationId.random(),
        ConnectionId.random(),
        "OPERATION_SUCCEEDED",
        true,
        "done",
        Instant.parse("2026-08-30T12:00:00Z"),
        "tester"
    );

    String json = service.exportJson(List.of(event));

    assertThat(json).contains("\"schemaVersion\":\"v2\"");
    assertThat(json).contains("2026-08-30T12:00:00Z");
    assertThat(json).contains("\"outcome\":\"SUCCESS\"");
  }

  private static final Instant NOW = Instant.parse("2026-12-17T08:00:00Z");
  private static final Path FILE = Path.of("ddl/changesets/a.yaml");
  private static final Path MASTER = Path.of("ddl/db.changelog-master.yaml");
  private static final ChangesetKey KEY = new ChangesetKey(FILE, "o\"neil", "2026121708-0001-a");

  private final Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
  private final Environment prod = new Environment(EnvironmentId.random(), "prod", new EnvironmentRank(2), true);
  private final LogicalDatabase orders = logicalDatabase("orders");
  private final LogicalDatabase billing = logicalDatabase("billing");

  @Test
  void recordChangesetDeletion_whenDeleted_appendsOneEventPerConnectionWithSharedOperationId() {
    InMemoryAuditRepository repository = new InMemoryAuditRepository();
    DatabaseConnection ordersDev = connection("orders-dev", dev, orders);
    DatabaseConnection ordersProd = connection("orders-prod", prod, orders);
    Project project = project(ordersDev, connection("billing-dev", dev, billing), ordersProd);

    service(repository).recordChangesetDeletion(project, orders, KEY, FILE, MASTER, null);

    assertThat(repository.events).extracting(AuditRepository.AuditEvent::connectionId)
        .containsExactly(ordersDev.id(), ordersProd.id());
    assertThat(repository.events).extracting(AuditRepository.AuditEvent::operationId).containsOnly(
        repository.events.getFirst().operationId());
    // The store's two unique keys.
    assertThat(repository.events).extracting(AuditRepository.AuditEvent::eventSequence).doesNotHaveDuplicates();
    assertThat(repository.events).extracting(AuditRepository.AuditEvent::eventId).doesNotHaveDuplicates();
    AuditRepository.AuditEvent event = repository.events.getLast();
    assertThat(event.eventType()).isEqualTo("CHANGESET_DELETED");
    assertThat(event.operationType()).isEqualTo("CHANGESET_DELETE");
    assertThat(event.success()).isTrue();
    assertThat(event.errorCode()).isNull();
    assertThat(event.sanitizedError()).isNull();
    assertThat(event.message()).isEqualTo("Deleted changeset 2026121708-0001-a by o\"neil (" + FILE + ") from "
        + MASTER);
    assertThat(event.changesetsJson()).contains("\"id\":\"2026121708-0001-a\"", "\"author\":\"o\\\"neil\"");
    assertThat(event.actor()).isEqualTo("tester");
    assertThat(event.occurredAt()).isEqualTo(NOW);
    assertThat(event.projectId()).isEqualTo(project.id().value().toString());
    assertThat(event.projectName()).isEqualTo("demo");
    assertThat(event.environmentId()).isEqualTo(prod.id().value().toString());
    assertThat(event.environmentName()).isEqualTo("prod");
    assertThat(event.connectionName()).isEqualTo("orders-prod");
    assertThat(event.logicalDatabaseId()).isEqualTo(orders.id().value().toString());
  }

  @Test
  void recordChangesetDeletion_whenRefused_recordsFailureWithErrorCode() {
    InMemoryAuditRepository repository = new InMemoryAuditRepository();

    service(repository).recordChangesetDeletion(project(connection("orders-dev", dev, orders)), orders, KEY, FILE,
        MASTER, ErrorCode.CHANGESET_NOT_PENDING);

    AuditRepository.AuditEvent event = repository.events.getFirst();
    assertThat(event.success()).isFalse();
    assertThat(event.errorCode()).isEqualTo("CHANGESET_NOT_PENDING");
    assertThat(event.message()).startsWith("Could not delete changeset 2026121708-0001-a");
  }

  @Test
  void recordChangesetDeletion_whenNoConnections_recordsNothing() {
    InMemoryAuditRepository repository = new InMemoryAuditRepository();

    service(repository).recordChangesetDeletion(project(connection("billing-dev", dev, billing)), orders, KEY,
        FILE, MASTER, null);

    assertThat(repository.events).isEmpty();
  }

  @Test
  void recordChangesetDeletion_whenStoreFails_throwsAuditUnavailable() {
    AuditService service = service(new InMemoryAuditRepository() {
      @Override
      public void append(AuditEvent event) {
        throw new IllegalStateException("disk full");
      }
    });
    Project project = project(connection("orders-dev", dev, orders));

    assertThatThrownBy(() -> service.recordChangesetDeletion(project, orders, KEY, FILE, MASTER, null))
        .isInstanceOfSatisfying(CoreException.class,
            exception -> assertThat(exception.getCode()).isEqualTo(ErrorCode.AUDIT_UNAVAILABLE));
  }

  private static AuditService service(AuditRepository repository) {
    return new AuditService(repository, () -> NOW, () -> "tester");
  }

  private Project project(DatabaseConnection... connections) {
    return new Project(ProjectId.random(), "demo", 1, Path.of("."), List.of(dev, prod), List.of(orders, billing),
        List.of(connections));
  }

  private static LogicalDatabase logicalDatabase(String name) {
    return new LogicalDatabase(LogicalDatabaseId.random(), name, new ChangelogRoots(MASTER, null));
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(),
        EngineType.POSTGRESQL, new ConnectionEndpoint("localhost", 5432, "orders", null, null), "app",
        CredentialId.random(), new ArtifactId("sha256-postgres", "org.postgresql:postgresql:42.7.3"));
  }

  private static class InMemoryAuditRepository implements AuditRepository {

    private final List<AuditEvent> events = new ArrayList<>();

    @Override
    public void append(AuditEvent event) {
      events.add(event);
    }

    @Override
    public List<AuditEvent> findByConnection(ConnectionId connectionId, int limit) {
      return List.of();
    }
  }
}
