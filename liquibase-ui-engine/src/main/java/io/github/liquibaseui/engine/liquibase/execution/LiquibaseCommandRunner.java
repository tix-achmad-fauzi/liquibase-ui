package io.github.liquibaseui.engine.liquibase.execution;

import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.engine.liquibase.changelog.ChangelogPaths;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import io.github.liquibaseui.engine.runtime.OpenDatabase;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.exception.CommandExecutionException;
import liquibase.resource.DirectoryResourceAccessor;
import liquibase.resource.ResourceAccessor;

/**
 * Shared plumbing for Liquibase commands against one connection (docs/v7/TECH.md §9.3):
 *
 * <ul>
 *   <li>Picks the changelog for the operation: the DML root for {@code DML_UPDATE}, the DDL root
 *       otherwise. Paths are relative to the project root and must stay inside it.</li>
 *   <li>Scopes the tracking tables on the per-operation {@link Database}:
 *       {@code DATABASECHANGELOG[_DML]} / {@code DATABASECHANGELOGLOCK[_DML]}.</li>
 *   <li>Roots Liquibase's resource access at the project directory, so changelog file names in the
 *       tracking table stay relative (as with the Liquibase CLI run from the project root).</li>
 *   <li>Runs commands through Liquibase's command API only; nothing here writes SQL against the
 *       tracking tables (AC24).</li>
 * </ul>
 */
public class LiquibaseCommandRunner {

  private final LiquibaseConnectionRuntime runtime;

  public LiquibaseCommandRunner(LiquibaseConnectionRuntime runtime) {
    this.runtime = Objects.requireNonNull(runtime, "runtime is required");
  }

  /** Work with a prepared database and changelog inside the project resource scope. */
  @FunctionalInterface
  public interface PreparedWork<T> {
    T run(PreparedOperation operation) throws Exception;
  }

  /** Database with scoped tracking tables, and the changelog path relative to the project root. */
  public record PreparedOperation(OpenDatabase open, String changelogFile, ResourceAccessor resourceAccessor) {

    public Database database() {
      return open.database();
    }

    /** New command with the database and changelog set; the caller adds command arguments. */
    public CommandScope command(String[] commandName) throws CommandExecutionException {
      return new CommandScope(commandName)
          .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database())
          .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, changelogFile);
    }
  }

  public <T> T run(
      ConnectionId connectionId,
      OperationType operationType,
      String trackingTableName,
      String lockTableName,
      PreparedWork<T> work
  ) {
    return run(connectionId, operationType, trackingTableName, lockTableName, true, work);
  }

  /**
   * Like {@link #run} but without resolving a changelog ({@code changelogFile} is {@code null}),
   * for lock inspection and release, which must work even when the changelog is broken.
   */
  public <T> T runWithoutChangelog(
      ConnectionId connectionId,
      OperationType operationType,
      String trackingTableName,
      String lockTableName,
      PreparedWork<T> work
  ) {
    return run(connectionId, operationType, trackingTableName, lockTableName, false, work);
  }

  private <T> T run(
      ConnectionId connectionId,
      OperationType operationType,
      String trackingTableName,
      String lockTableName,
      boolean withChangelog,
      PreparedWork<T> work
  ) {
    requireScopedTables(operationType, trackingTableName, lockTableName);
    return runtime.withDatabase(connectionId, open -> {
      String changelogFile = withChangelog ? changelogFile(open, operationType) : null;
      open.database().setDatabaseChangeLogTableName(trackingTableName);
      open.database().setDatabaseChangeLogLockTableName(lockTableName);
      try (DirectoryResourceAccessor accessor = new DirectoryResourceAccessor(open.projectRoot())) {
        return Scope.child(
            Map.of(Scope.Attr.resourceAccessor.name(), accessor),
            () -> work.run(new PreparedOperation(open, changelogFile, accessor))
        );
      }
    });
  }

  /** Runs a command that writes SQL to its output and returns that SQL. */
  public static String captureSql(PreparedOperation operation, String[] commandName, Consumer<CommandScope> arguments)
      throws Exception {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    CommandScope command = operation.command(commandName);
    arguments.accept(command);
    command.setOutput(output).execute();
    return output.toString(StandardCharsets.UTF_8);
  }

  static void requireScopedTables(OperationType operationType, String trackingTableName, String lockTableName) {
    boolean dml = operationType.dml();
    String expectedTracking = dml ? ChangelogRoots.DML_TRACKING_TABLE : ChangelogRoots.DDL_TRACKING_TABLE;
    String expectedLock = dml ? ChangelogRoots.DML_LOCK_TABLE : ChangelogRoots.DDL_LOCK_TABLE;
    if (!expectedTracking.equals(trackingTableName) || !expectedLock.equals(lockTableName)) {
      throw new CoreException(
          ErrorCode.VALIDATION_FAILED,
          operationType + " must use " + expectedTracking + " and " + expectedLock
      );
    }
  }

  private static String changelogFile(OpenDatabase open, OperationType operationType) {
    ChangelogRoots roots = open.changelogs();
    Path relative = operationType.dml()
        ? roots.dmlRootOptional().orElseThrow(() -> new CoreException(
            ErrorCode.VALIDATION_FAILED, "The logical database has no DML changelog"))
        : roots.ddlRoot();
    return ChangelogPaths.relativeInside(open.projectRoot(), relative);
  }
}
