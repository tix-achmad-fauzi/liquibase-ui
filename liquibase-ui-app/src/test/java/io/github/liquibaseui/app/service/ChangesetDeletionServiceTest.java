package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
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
import io.github.liquibaseui.core.port.ConnectionOperationLock;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.service.AuditService;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.StatusService;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ChangesetDeletionServiceTest {

  private static final String DDL_MASTER = "ddl/db.changelog-master.yaml";
  private static final String DML_MASTER = "dml/db.changelog-master.yaml";
  private static final ChangesetKey FIRST = key("ddl/changesets/a.yaml", "a");
  private static final ChangesetKey SECOND = key("ddl/changesets/b.yaml", "b");
  private static final ChangesetKey DATA_FIX = key("dml/changesets/d.yaml", "d");

  @TempDir
  Path tempDir;

  private final Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
  private final Environment prod = new Environment(EnvironmentId.random(), "prod", new EnvironmentRank(2), true);
  private final Environment unused = new Environment(EnvironmentId.random(), "qa", new EnvironmentRank(3), false);
  private final LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders",
      new ChangelogRoots(Path.of(DDL_MASTER), Path.of(DML_MASTER)));
  private final DatabaseConnection devConnection = connection("orders-dev", dev, orders);
  private final DatabaseConnection prodConnection = connection("orders-prod", prod, orders);

  private final FakeState state = new FakeState();
  private final List<AuditRepository.AuditEvent> events = new ArrayList<>();
  private final List<ConnectionId> locked = new ArrayList<>();
  private boolean auditFails;

  @BeforeEach
  void writeProject() throws IOException {
    write("ddl/changesets/a.yaml", changeset("a"));
    write("ddl/changesets/b.yaml", changeset("b"));
    write(DDL_MASTER, master("changesets/a.yaml", "changesets/b.yaml"));
    write("dml/changesets/d.yaml", changeset("d"));
    write(DML_MASTER, master("changesets/d.yaml"));
    for (ConnectionId id : List.of(devConnection.id(), prodConnection.id())) {
      state.set(id, ChangelogRoots.DDL_TRACKING_TABLE, FIRST, ChangesetState.PENDING);
      state.set(id, ChangelogRoots.DDL_TRACKING_TABLE, SECOND, ChangesetState.PENDING);
      state.set(id, ChangelogRoots.DML_TRACKING_TABLE, DATA_FIX, ChangesetState.PENDING);
    }
  }

  @Test
  void delete_whenPendingEverywhere_removesIncludeAndFileAndAuditsEachConnection() throws IOException {
    var deletion = service().delete(tempDir, project(), orders, ChangelogStream.DDL, FIRST);

    assertTrue(deletion.audited());
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets/a.yaml")));
    assertEquals(master("changesets/b.yaml"), Files.readString(tempDir.resolve(DDL_MASTER)));
    assertEquals(List.of(SECOND), new ChangelogService(new LiquibaseChangelogInspector())
        .list(ConnectionId.random(), tempDir, Path.of(DDL_MASTER)).stream().map(value -> value.key()).toList());
    assertEquals(2, events.size());
    assertTrue(events.stream().allMatch(AuditRepository.AuditEvent::success));
    assertEquals(sortedConnectionIds(), locked);
  }

  private List<ConnectionId> sortedConnectionIds() {
    return List.of(devConnection.id(), prodConnection.id()).stream()
        .sorted(Comparator.comparing(ConnectionId::value))
        .toList();
  }

  @Test
  void delete_whenIncludeIsRootRelative_removesIt() throws IOException {
    write(DDL_MASTER, """
        databaseChangeLog:
          - include:
              file: ddl/changesets/a.yaml
        """);

    service().delete(tempDir, project(), orders, ChangelogStream.DDL, FIRST);

    assertFalse(Files.exists(tempDir.resolve("ddl/changesets/a.yaml")));
    assertEquals("databaseChangeLog: []\n", Files.readString(tempDir.resolve(DDL_MASTER)));
  }

  @ParameterizedTest
  @EnumSource(value = ChangesetState.class, names = {"DEPLOYED", "FAILED", "CHECKSUM_DRIFT"})
  void delete_whenRecordedInOneEnvironment_isRefusedAndAudited(ChangesetState recorded) throws IOException {
    assertTrue(service().deletability(tempDir, project(), orders).get(ChangelogStream.DDL).deletable()
        .contains(FIRST));
    state.set(prodConnection.id(), ChangelogRoots.DDL_TRACKING_TABLE, FIRST, recorded);

    assertRefused(ErrorCode.CHANGESET_NOT_PENDING, ChangelogStream.DDL, FIRST);
  }

  @Test
  void delete_whenAnEnvironmentDoesNotListTheChangeset_isRefused() throws IOException {
    state.statuses.get(prodConnection.id() + ChangelogRoots.DDL_TRACKING_TABLE).remove(FIRST);

    assertRefused(ErrorCode.CHANGESET_NOT_PENDING, ChangelogStream.DDL, FIRST);
  }

  @Test
  void unreadableEnvironment_blocksDeletabilityAndDeleteWithItsCode() throws IOException {
    state.failures.put(prodConnection.id(), ErrorCode.HOST_UNREACHABLE);

    var ddl = service().deletability(tempDir, project(), orders).get(ChangelogStream.DDL);

    assertEquals("prod", ddl.blocker().orElseThrow().environmentName());
    assertEquals(ErrorCode.HOST_UNREACHABLE, ddl.blocker().orElseThrow().code());
    assertTrue(ddl.deletable().isEmpty());
    assertRefused(ErrorCode.HOST_UNREACHABLE, ChangelogStream.DDL, FIRST);
  }

  @Test
  void deletability_whenEnvironmentHasNoConnection_ignoresIt() {
    var result = service().deletability(tempDir, project(), orders);

    assertEquals(Set.of(FIRST, SECOND), result.get(ChangelogStream.DDL).deletable());
    assertEquals(Set.of(DATA_FIX), result.get(ChangelogStream.DML).deletable());
    assertTrue(result.get(ChangelogStream.DDL).blocker().isEmpty());
  }

  @Test
  void brokenDmlMaster_doesNotStopADdlDelete() throws IOException {
    write(DML_MASTER, "databaseChangeLog:\n  - changeSet: [not, a, changeset]\n");

    var result = service().deletability(tempDir, project(), orders);

    assertEquals(Set.of(FIRST, SECOND), result.get(ChangelogStream.DDL).deletable());
    assertTrue(result.get(ChangelogStream.DML).deletable().isEmpty());

    service().delete(tempDir, project(), orders, ChangelogStream.DDL, FIRST);

    assertFalse(Files.exists(tempDir.resolve("ddl/changesets/a.yaml")));
  }

  @Test
  void inlineChangeset_isNotDeletable() throws IOException {
    write(DDL_MASTER, """
        databaseChangeLog:
          - changeSet:
              id: "inline"
              author: "tester"
              changes:
                - sql:
                    sql: SELECT 1
        """);

    assertNotDeletable(key(DDL_MASTER, "inline"));
  }

  @Test
  void changesetSharingItsFile_isNotDeletable() throws IOException {
    write("ddl/changesets/a.yaml", changeset("a") + changeset("a2").replace("databaseChangeLog:\n", ""));

    assertNotDeletable(FIRST);
  }

  @Test
  void changesetIncludedThroughAnotherFile_isNotDeletable() throws IOException {
    write("ddl/more.yaml", master("changesets/a.yaml"));
    write(DDL_MASTER, master("more.yaml"));

    assertNotDeletable(FIRST);
  }

  @Test
  void changesetOutsideTheChangesetsFolder_isNotDeletable() throws IOException {
    write("ddl/other/c.yaml", changeset("c"));
    write(DDL_MASTER, master("other/c.yaml"));

    assertNotDeletable(key("ddl/other/c.yaml", "c"));
  }

  @Test
  void fileUsedByAnotherMaster_isNotDeletable() throws IOException {
    write("billing/master.yaml", """
        databaseChangeLog:
          - include:
              file: ddl/changesets/a.yaml
        """);
    LogicalDatabase billing = new LogicalDatabase(LogicalDatabaseId.random(), "billing",
        new ChangelogRoots(Path.of("billing/master.yaml"), null));
    Project project = project(List.of(orders, billing));

    var ddl = service().deletability(tempDir, project, orders).get(ChangelogStream.DDL);

    assertEquals(Set.of(FIRST), ddl.notDeletable());
    assertEquals(Set.of(SECOND), ddl.deletable());
  }

  @Test
  void delete_whenFileDeleteFails_restoresTheMasterByteForByte() throws IOException {
    write(DDL_MASTER, master("changesets/a.yaml").replace("\n", "\r\n"));
    byte[] before = Files.readAllBytes(tempDir.resolve(DDL_MASTER));
    ChangesetDeletionService service = service(file -> {
      throw new IOException("read-only");
    });

    CoreException failure = assertThrows(CoreException.class,
        () -> service.delete(tempDir, project(), orders, ChangelogStream.DDL, FIRST));

    assertEquals(ErrorCode.UNEXPECTED_ENGINE_ERROR, failure.getCode());
    assertArrayEquals(before, Files.readAllBytes(tempDir.resolve(DDL_MASTER)));
    assertTrue(Files.exists(tempDir.resolve("ddl/changesets/a.yaml")));
    assertFalse(events.getFirst().success());
  }

  @Test
  void delete_whenDml_checksTheDmlTrackingTable() throws IOException {
    state.set(devConnection.id(), ChangelogRoots.DML_TRACKING_TABLE, DATA_FIX, ChangesetState.DEPLOYED);

    assertRefused(ErrorCode.CHANGESET_NOT_PENDING, ChangelogStream.DML, DATA_FIX);
    assertTrue(state.tables.stream().allMatch(ChangelogRoots.DML_TRACKING_TABLE::equals));
  }

  @Test
  void delete_whenAuditFailsAfterwards_keepsTheDeleteAndReportsIt() {
    auditFails = true;

    var deletion = service().delete(tempDir, project(), orders, ChangelogStream.DDL, FIRST);

    assertFalse(deletion.audited());
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets/a.yaml")));
  }

  // --- helpers ---

  private void assertNotDeletable(ChangesetKey key) throws IOException {
    for (ConnectionId id : List.of(devConnection.id(), prodConnection.id())) {
      state.set(id, ChangelogRoots.DDL_TRACKING_TABLE, key, ChangesetState.PENDING);
    }
    var ddl = service().deletability(tempDir, project(), orders).get(ChangelogStream.DDL);
    assertTrue(ddl.notDeletable().contains(key), ddl.toString());
    assertFalse(ddl.deletable().contains(key));
    assertRefused(ErrorCode.CHANGESET_NOT_DELETABLE, ChangelogStream.DDL, key);
  }

  private void assertRefused(ErrorCode code, ChangelogStream stream, ChangesetKey key) throws IOException {
    Path master = tempDir.resolve(stream == ChangelogStream.DDL ? DDL_MASTER : DML_MASTER);
    byte[] before = Files.readAllBytes(master);

    CoreException failure = assertThrows(CoreException.class,
        () -> service().delete(tempDir, project(), orders, stream, key));

    assertEquals(code, failure.getCode());
    assertArrayEquals(before, Files.readAllBytes(master));
    assertTrue(Files.exists(tempDir.resolve(key.path())));
    assertEquals(2, events.size());
    assertEquals(code.name(), events.getFirst().errorCode());
    assertFalse(events.getFirst().success());
  }

  private ChangesetDeletionService service() {
    return service(Files::delete);
  }

  private ChangesetDeletionService service(ChangesetDeletionService.FileRemover remover) {
    AuditRepository repository = new AuditRepository() {
      @Override
      public void append(AuditEvent event) {
        if (auditFails) {
          throw new IllegalStateException("disk full");
        }
        events.add(event);
      }

      @Override
      public List<AuditEvent> findByConnection(ConnectionId connectionId, int limit) {
        return List.of();
      }
    };
    ConnectionOperationLock lock = new ConnectionOperationLock() {
      @Override
      public <T> T withLock(ConnectionId connectionId, LockedOperation<T> operation) {
        locked.add(connectionId);
        return operation.run();
      }
    };
    return new ChangesetDeletionService(new ChangelogService(new LiquibaseChangelogInspector()),
        new StatusService(state), new AuditService(repository, Instant::now, () -> "tester"), lock,
        new MasterChangelogLocks(), remover);
  }

  private Project project() {
    return project(List.of(orders));
  }

  private Project project(List<LogicalDatabase> databases) {
    return new Project(ProjectId.random(), "demo", 1, tempDir, List.of(dev, prod, unused), databases,
        List.of(devConnection, prodConnection));
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(),
        EngineType.POSTGRESQL, new ConnectionEndpoint("localhost", 5432, "orders", null, null), "app",
        CredentialId.random(), new ArtifactId("sha256-postgres", "org.postgresql:postgresql:42.7.3"));
  }

  private static ChangesetKey key(String path, String id) {
    return new ChangesetKey(Path.of(path), "tester", id);
  }

  private static String changeset(String id) {
    return """
        databaseChangeLog:
          - changeSet:
              id: "%s"
              author: "tester"
              changes:
                - sql:
                    sql: SELECT 1
        """.formatted(id);
  }

  private static String master(String... files) {
    StringBuilder text = new StringBuilder("databaseChangeLog:\n");
    for (String file : files) {
      text.append("  - include:\n      file: ").append(file).append("\n      relativeToChangelogFile: true\n");
    }
    return text.toString();
  }

  private void write(String relative, String text) throws IOException {
    Path file = tempDir.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  private static final class FakeState implements DatabaseStateReader {

    private final Map<String, Map<ChangesetKey, ChangesetState>> statuses = new HashMap<>();
    private final Map<ConnectionId, ErrorCode> failures = new HashMap<>();
    private final List<String> tables = new CopyOnWriteArrayList<>();

    void set(ConnectionId id, String table, ChangesetKey key, ChangesetState state) {
      statuses.computeIfAbsent(id + table, ignored -> new HashMap<>()).put(key, state);
    }

    @Override
    public List<ChangesetStatus> status(ConnectionId connectionId, String trackingTableName) {
      tables.add(trackingTableName);
      if (failures.containsKey(connectionId)) {
        throw new CoreException(failures.get(connectionId), "unavailable");
      }
      return statuses.getOrDefault(connectionId + trackingTableName, Map.of()).entrySet().stream()
          .map(entry -> new ChangesetStatus(entry.getKey(), null, entry.getValue()))
          .toList();
    }

    @Override
    public List<ChangesetStatus> status(ConnectionId connectionId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<HistoryEntry> history(ConnectionId connectionId, int limit) {
      return List.of();
    }
  }
}
