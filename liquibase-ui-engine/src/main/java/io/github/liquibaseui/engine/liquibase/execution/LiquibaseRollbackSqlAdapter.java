package io.github.liquibaseui.engine.liquibase.execution;

import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.RollbackService.RollbackSqlResult;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseCommandRunner.PreparedOperation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import liquibase.change.Change;
import liquibase.changelog.ChangeLogHistoryServiceFactory;
import liquibase.changelog.ChangeLogParameters;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.changelog.RanChangeSet;
import liquibase.database.Database;
import liquibase.exception.RollbackImpossibleException;
import liquibase.parser.ChangeLogParserFactory;
import liquibase.sql.Sql;
import liquibase.sqlgenerator.SqlGeneratorFactory;
import liquibase.statement.SqlStatement;
import liquibase.statement.core.RemoveChangeSetRanStatusStatement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The SQL that rolling back one applied changeset runs (docs/v9/TECH.md §2.4, method A). Read-only:
 * statements are generated through Liquibase's own change and SQL-generator classes and never
 * executed, and the applied changesets come from Liquibase's history service.
 *
 * <p>A row is the changeset's explicit rollback changes, or else the automatic rollback of its
 * changes in reverse order (as {@code ChangeSet.rollback} does), followed by the statement that
 * removes the changeset from the tracking table. That statement is part of what the whole-target
 * preview runs, so it is part of the row. Lock and unlock statements are not.
 *
 * <p>The adapter tries every changeset the target covers. A changeset that cannot be rolled back
 * comes back as that row's error; {@link RollbackService#scopeWithSql} only shows SQL for rows whose
 * rollback is defined and supported. Output is passed through {@link RedactionSanitizer}.
 */
public class LiquibaseRollbackSqlAdapter implements RollbackService.RollbackSqlReader {

  private static final Logger LOG = LoggerFactory.getLogger(LiquibaseRollbackSqlAdapter.class);

  private final LiquibaseCommandRunner runner;

  public LiquibaseRollbackSqlAdapter(LiquibaseCommandRunner runner) {
    this.runner = Objects.requireNonNull(runner, "runner is required");
  }

  @Override
  public Map<String, RollbackSqlResult> read(ConnectionId connectionId, RollbackTarget target) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(target, "target is required");
    OperationType type = target.selector().operationType();
    return runner.run(connectionId, type, type.trackingTable(), type.lockTable(),
        operation -> sqlPerChangeset(operation, target));
  }

  /** Newest first, keyed like {@code LiquibaseRollbackAdapter}: {@code changeLog::id::author}. */
  static Map<String, RollbackSqlResult> sqlPerChangeset(PreparedOperation operation, RollbackTarget target)
      throws Exception {
    Database database = operation.database();
    List<RanChangeSet> applied = new ArrayList<>(
        ChangeLogHistoryServiceFactory.getInstance().getChangeLogService(database).getRanChangeSets());
    applied.sort(Comparator.comparing(RanChangeSet::getDateExecuted, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparing(RanChangeSet::getOrderExecuted, Comparator.nullsFirst(Comparator.naturalOrder())));
    List<RanChangeSet> covered = LiquibaseRollbackAdapter.covered(applied, target);
    DatabaseChangeLog changeLog = ChangeLogParserFactory.getInstance()
        .getParser(operation.changelogFile(), operation.resourceAccessor())
        .parse(operation.changelogFile(), new ChangeLogParameters(database), operation.resourceAccessor());

    Map<String, RollbackSqlResult> rows = new LinkedHashMap<>();
    for (RanChangeSet ran : covered) {
      String identifier = ran.getChangeLog() + "::" + ran.getId() + "::" + ran.getAuthor();
      rows.put(identifier, row(identifier, changeLog.getChangeSet(ran), database));
    }
    return Collections.unmodifiableMap(rows);
  }

  private static RollbackSqlResult row(String identifier, ChangeSet changeSet, Database database) {
    if (changeSet == null) {
      return RollbackSqlResult.ofError(ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS);
    }
    try {
      return RollbackSqlResult.ofSql(RedactionSanitizer.redact(sql(changeSet, database)));
    } catch (RollbackImpossibleException failure) {
      return RollbackSqlResult.ofError(ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS);
    } catch (Exception failure) {
      // Only the type is logged: the message may carry SQL or connection details.
      LOG.warn("Rollback SQL could not be generated for {} ({})", identifier, failure.getClass().getSimpleName());
      return RollbackSqlResult.ofError(ErrorCode.UNEXPECTED_ENGINE_ERROR);
    }
  }

  private static String sql(ChangeSet changeSet, Database database) throws Exception {
    List<SqlStatement> statements = new ArrayList<>();
    List<Change> explicit = changeSet.getRollback().getChanges();
    if (!explicit.isEmpty()) {
      for (Change change : explicit) {
        statements.addAll(List.of(change.generateStatements(database)));
      }
    } else {
      List<Change> changes = changeSet.getChanges();
      for (int i = changes.size() - 1; i >= 0; i--) {
        statements.addAll(List.of(changes.get(i).generateRollbackStatements(database)));
      }
    }
    statements.add(new RemoveChangeSetRanStatusStatement(changeSet));

    List<String> texts = new ArrayList<>();
    for (SqlStatement statement : statements) {
      for (Sql sql : SqlGeneratorFactory.getInstance().generateSql(statement, database)) {
        texts.add(sql.toSql() + sql.getEndDelimiter());
      }
    }
    return String.join("\n\n", texts);
  }
}
