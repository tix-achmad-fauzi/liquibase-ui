package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import io.github.liquibaseui.core.service.RollbackService.RollbackSqlResult;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseCommandRunner.PreparedOperation;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import io.github.liquibaseui.engine.runtime.OpenDatabase;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCommandStep;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.RollbackCountSqlCommandStep;
import liquibase.command.core.RollbackSqlCommandStep;
import liquibase.command.core.RollbackToDateCommandStep;
import liquibase.command.core.RollbackToDateSqlCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.DirectoryResourceAccessor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Per-changeset rollback SQL on H2 (docs/v9 AC-V9-1 to AC-V9-4). The fixture holds changesets with
 * automatic rollback, an explicit rollback, several changes in one changeset, a rollback that
 * carries fake credentials, and one changeset with no rollback at all.
 */
class RollbackSqlAdapterTest {

  private static final String CHANGELOG = "changelog.yaml";
  private static final String FAKE_PASSWORD = "fake-pass-for-test";

  private static final String FIXTURE = """
      databaseChangeLog:
        - changeSet:
            id: "1-create-account"
            author: lbui
            changes:
              - createTable:
                  tableName: account
                  columns:
                    - column: {name: id, type: int, constraints: {primaryKey: true}}
                    - column: {name: name, type: varchar(50)}
        - changeSet:
            id: "2-add-columns"
            author: lbui
            changes:
              - addColumn:
                  tableName: account
                  columns:
                    - column: {name: email, type: varchar(100)}
              - addColumn:
                  tableName: account
                  columns:
                    - column: {name: phone, type: varchar(30)}
        - changeSet:
            id: "3-index"
            author: lbui
            changes:
              - createIndex:
                  tableName: account
                  indexName: idx_account_email
                  columns:
                    - column: {name: email}
        - changeSet:
            id: "4-explicit-rollback"
            author: lbui
            changes:
              - sql:
                  sql: "CREATE TABLE audit_log (id INT, note VARCHAR(20))"
            rollback:
              - sql:
                  sql: "DROP TABLE audit_log"
        - changeSet:
            id: "5-credentials-in-rollback"
            author: lbui
            changes:
              - sql:
                  sql: "CREATE TABLE conn (id INT, url VARCHAR(20))"
            rollback:
              - sql:
                  sql: "DROP TABLE conn -- jdbc:postgresql://admin:%1$s@db/app password=%1$s"
        - changeSet:
            id: "6-no-rollback"
            author: lbui
            changes:
              - sql:
                  sql: "INSERT INTO account (id, name) VALUES (1, 'a')"
      """.formatted(FAKE_PASSWORD);

  private static final String ID_5 = CHANGELOG + "::5-credentials-in-rollback::lbui";
  private static final String ID_4 = CHANGELOG + "::4-explicit-rollback::lbui";
  private static final String ID_3 = CHANGELOG + "::3-index::lbui";
  private static final String ID_2 = CHANGELOG + "::2-add-columns::lbui";
  private static final String ID_1 = CHANGELOG + "::1-create-account::lbui";
  private static final String ID_6 = CHANGELOG + "::6-no-rollback::lbui";

  @TempDir
  Path projectRoot;

  private String jdbcUrl;
  private Connection keepAlive;
  private Database database;

  @BeforeEach
  void openDatabase() throws Exception {
    jdbcUrl = "jdbc:h2:mem:rbsql" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1";
    keepAlive = connect();
    database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(keepAlive));
    database.setDatabaseChangeLogTableName(ChangelogRoots.DDL_TRACKING_TABLE);
    database.setDatabaseChangeLogLockTableName(ChangelogRoots.DDL_LOCK_TABLE);
    Files.writeString(projectRoot.resolve(CHANGELOG), FIXTURE);
  }

  @AfterEach
  void closeDatabase() throws Exception {
    database.close();
    keepAlive.close();
  }

  @Test
  void sqlPerChangeset_forCountTagAndDate_joinedEqualsTheWholeTargetPreview() throws Exception {
    Instant[] cutoff = new Instant[1];
    inScope(() -> {
      update(1);
      update(1);
      tag("release-1");
      Thread.sleep(60);
      cutoff[0] = Instant.now();
      Thread.sleep(60);
      update(3);
    }, null);

    List<RollbackTarget> targets = List.of(
        RollbackTarget.byCount(5),
        RollbackTarget.byCount(2),
        RollbackTarget.byTag("release-1"),
        RollbackTarget.byDate(cutoff[0]));
    List<Integer> rowCounts = new ArrayList<>();
    for (RollbackTarget target : targets) {
      inScope(() -> {
      }, operation -> {
        Map<String, RollbackSqlResult> rows = rows(operation, target);
        String joined = String.join("\n", rows.values().stream().map(row -> row.sql().orElseThrow()).toList());

        assertThat(normalized(joined)).as(target.canonical()).isEqualTo(normalized(RedactionSanitizer.redact(wholePreview(operation, target))));
        rowCounts.add(rows.size());
      });
    }
    assertThat(rowCounts).as("count 5, count 2, tag release-1, date after the tag").containsExactly(5, 2, 3, 3);
  }

  @Test
  void sqlPerChangeset_returnsEveryCoveredChangesetNewestFirstUnderItsCandidateIdentifier() throws Exception {
    inScope(() -> update(5), operation -> {
      assertThat(rows(operation, RollbackTarget.byCount(2)).keySet())
          .containsExactly(ID_5, ID_4);
      assertThat(rows(operation, RollbackTarget.byCount(9)).keySet())
          .containsExactly(ID_5, ID_4, ID_3, ID_2, ID_1);
    });
  }

  @Test
  void sqlPerChangeset_showsTheStatementsOfEachRow() throws Exception {
    inScope(() -> update(5), operation -> {
      Map<String, RollbackSqlResult> rows = rows(operation, RollbackTarget.byCount(5));

      assertThat(sql(rows, ID_4)).contains("DROP TABLE audit_log;");
      assertThat(sql(rows, ID_3)).contains("DROP INDEX PUBLIC.idx_account_email;");
      assertThat(sql(rows, ID_1)).contains("DROP TABLE PUBLIC.account;");
      assertThat(sql(rows, ID_2))
          .as("changes of one changeset are undone in reverse order")
          .containsSubsequence("DROP COLUMN phone", "DROP COLUMN email");
      assertThat(rows.values()).allSatisfy(row -> assertThat(row.error()).isEmpty());
    });
  }

  @Test
  void sqlPerChangeset_redactsCredentialsInTheGeneratedSql() throws Exception {
    inScope(() -> update(5), operation -> {
      String row = sql(rows(operation, RollbackTarget.byCount(1)), ID_5);

      assertThat(row).contains("DROP TABLE conn").doesNotContain(FAKE_PASSWORD).contains("jdbc:postgresql://***@db/app");
      assertThat(row).contains("password=***");
    });
  }

  @Test
  void sqlPerChangeset_neverWritesToTheDatabaseOrTheTrackingTables() throws Exception {
    inScope(() -> update(5), operation -> {
      String before = snapshot();

      rows(operation, RollbackTarget.byCount(5));
      rows(operation, RollbackTarget.byCount(2));

      assertThat(snapshot()).isEqualTo(before);
      assertThat(before).contains("tracking=5").contains("locked=false");
    });
  }

  @Test
  void sqlPerChangeset_whenOneChangesetHasNoRollback_onlyThatRowFails() throws Exception {
    inScope(() -> update(6), operation -> {
      Map<String, RollbackSqlResult> rows = rows(operation, RollbackTarget.byCount(6));

      assertThat(rows.keySet()).containsExactly(ID_6, ID_5, ID_4, ID_3, ID_2, ID_1);
      assertThat(rows.get(ID_6).sql()).isEmpty();
      assertThat(rows.get(ID_6).error()).contains(ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS);
      assertThat(List.of(ID_5, ID_4, ID_3, ID_2, ID_1)).allSatisfy(id -> assertThat(rows.get(id).sql()).isPresent());
    });
  }

  @Test
  void sqlPerChangeset_whenAnAppliedChangesetIsMissingFromTheChangelog_thatRowFails() throws Exception {
    Files.writeString(projectRoot.resolve("other.yaml"), "databaseChangeLog: []\n");
    inScope(() -> update(2), null);

    try (DirectoryResourceAccessor accessor = new DirectoryResourceAccessor(projectRoot)) {
      Scope.child(Map.of(Scope.Attr.resourceAccessor.name(), accessor), () -> {
        Map<String, RollbackSqlResult> rows = LiquibaseRollbackSqlAdapter.sqlPerChangeset(
            operation(accessor, "other.yaml"), RollbackTarget.byCount(2));

        assertThat(rows.keySet()).containsExactly(ID_2, ID_1);
        assertThat(rows.values()).allSatisfy(row -> assertThat(row.error())
            .contains(ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS));
      });
    }
  }

  @Test
  void read_requiresARunnerAndDelegatesToItForTheConnection() {
    LiquibaseRollbackSqlAdapter adapter = new LiquibaseRollbackSqlAdapter(new LiquibaseCommandRunner(
        new LiquibaseConnectionRuntime(
            connectionId -> Optional.empty(),
            unused(SecretStore.class),
            unused(ArtifactRegistry.class),
            List.of(),
            request -> {
              throw new AssertionError("no tunnel expected");
            },
            new ConnectionFailureClassifier())));

    assertThatThrownBy(() -> new LiquibaseRollbackSqlAdapter(null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> adapter.read(null, RollbackTarget.byCount(1))).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> adapter.read(ConnectionId.random(), null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> adapter.read(ConnectionId.random(), RollbackTarget.byCount(1)))
        .hasMessageContaining(LiquibaseConnectionRuntime.NOT_OPEN_MESSAGE);
  }

  // ---- helpers ----

  @FunctionalInterface
  private interface Setup {
    void run() throws Exception;
  }

  @FunctionalInterface
  private interface Check {
    void run(PreparedOperation operation) throws Exception;
  }

  /** Runs {@code setup}, then {@code check} against a prepared operation, inside the project's resource scope. */
  private void inScope(Setup setup, Check check) throws Exception {
    try (DirectoryResourceAccessor accessor = new DirectoryResourceAccessor(projectRoot)) {
      Scope.child(Map.of(Scope.Attr.resourceAccessor.name(), accessor), () -> {
        setup.run();
        if (check != null) {
          check.run(operation(accessor, CHANGELOG));
        }
      });
    }
  }

  private PreparedOperation operation(DirectoryResourceAccessor accessor, String changelogFile) {
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(), "h2-test", EnvironmentId.random(), LogicalDatabaseId.random(), EngineType.POSTGRESQL,
        new ConnectionEndpoint("localhost", 5432, "app", null), "sa", CredentialId.random(),
        new ArtifactId("sha-test", "com.h2database:h2:2.4.240"));
    OpenDatabase open = new OpenDatabase(projectRoot, connection, new ChangelogRoots(Path.of(CHANGELOG), null), database);
    return new PreparedOperation(open, changelogFile, accessor);
  }

  private static Map<String, RollbackSqlResult> rows(PreparedOperation operation, RollbackTarget target)
      throws Exception {
    return LiquibaseRollbackSqlAdapter.sqlPerChangeset(operation, target);
  }

  private void update(int count) throws Exception {
    for (int i = 0; i < count; i++) {
      new CommandScope("updateCount")
          .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
          .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, CHANGELOG)
          .addArgumentValue("count", 1)
          .execute();
    }
  }

  private void tag(String tag) throws Exception {
    new CommandScope("tag")
        .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
        .addArgumentValue("tag", tag)
        .execute();
  }

  /** The existing whole-target preview, produced the way {@code LiquibaseRollbackAdapter.generate} does. */
  private static String wholePreview(PreparedOperation operation, RollbackTarget target) throws Exception {
    return switch (target.selector()) {
      case TAG -> LiquibaseCommandRunner.captureSql(operation, RollbackSqlCommandStep.COMMAND_NAME,
          command -> command.addArgumentValue(RollbackCommandStep.TAG_ARG, target.tag()));
      case COUNT -> LiquibaseCommandRunner.captureSql(operation, RollbackCountSqlCommandStep.COMMAND_NAME,
          command -> command.addArgumentValue(RollbackCountCommandStep.COUNT_ARG, target.count()));
      case DATE -> LiquibaseCommandRunner.captureSql(operation, RollbackToDateSqlCommandStep.COMMAND_NAME,
          command -> command.addArgumentValue(RollbackToDateCommandStep.DATE_ARG, Date.from(target.dateUtc())));
    };
  }

  /** Drops comments, blank lines and the lock/unlock statements that wrap a whole-target preview. */
  private static String normalized(String sql) {
    StringBuilder out = new StringBuilder();
    for (String line : sql.split("\\R")) {
      String trimmed = line.strip();
      if (trimmed.isEmpty() || trimmed.startsWith("--") || trimmed.contains(ChangelogRoots.DDL_LOCK_TABLE)) {
        continue;
      }
      out.append(trimmed).append('\n');
    }
    return out.toString().strip();
  }

  private static String sql(Map<String, RollbackSqlResult> rows, String id) {
    return rows.get(id).sql().orElseThrow(() -> new AssertionError("no SQL for " + id));
  }

  /** Not {@code DriverManager}: other engine tests deregister JDBC drivers, so it may not know H2 here. */
  private Connection connect() throws SQLException {
    Properties credentials = new Properties();
    credentials.setProperty("user", "sa");
    credentials.setProperty("password", "");
    return new org.h2.Driver().connect(jdbcUrl, credentials);
  }

  /** Tracking rows, lock state and every column, read straight from the scratch H2 (test-only). */
  private String snapshot() throws SQLException {
    StringBuilder out = new StringBuilder();
    try (Connection connection = connect();
        Statement statement = connection.createStatement()) {
      try (ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + ChangelogRoots.DDL_TRACKING_TABLE)) {
        rows.next();
        out.append("tracking=").append(rows.getLong(1)).append(';');
      }
      try (ResultSet lock = statement.executeQuery("SELECT LOCKED FROM " + ChangelogRoots.DDL_LOCK_TABLE)) {
        lock.next();
        out.append("locked=").append(lock.getBoolean(1)).append(';');
      }
      try (ResultSet columns = statement.executeQuery(
          "SELECT TABLE_NAME, COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = 'PUBLIC' ORDER BY 1, 2")) {
        while (columns.next()) {
          out.append(columns.getString(1)).append('.').append(columns.getString(2)).append(',');
        }
      }
    }
    return out.toString();
  }

  @SuppressWarnings("unchecked")
  private static <T> T unused(Class<T> type) {
    return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
      throw new AssertionError("unexpected call: " + method.getName());
    });
  }
}
