package io.github.liquibaseui.engine.liquibase.status;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseCommandRunner;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import liquibase.change.CheckSum;
import liquibase.changelog.ChangeLogHistoryServiceFactory;
import liquibase.changelog.ChangeLogParameters;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.changelog.RanChangeSet;
import liquibase.parser.ChangeLogParserFactory;

/**
 * Live status and history for {@link LiquibaseDatabaseStateReader} (docs/v7/TECH.md §9.3), read
 * through Liquibase's history service, never by SQL against the tracking tables.
 *
 * <ul>
 *   <li>Status: applied changesets first, in execution order ({@code DEPLOYED} with the database
 *       checksum; {@code FAILED} for exec type FAILED), then changelog changesets not yet applied
 *       ({@code PENDING} with the changelog checksum).</li>
 *   <li>History: applied changesets, newest first.</li>
 *   <li>The tracking table picks DDL ({@code DATABASECHANGELOG}, DDL changelog) or DML
 *       ({@code DATABASECHANGELOG_DML}, DML changelog).</li>
 * </ul>
 *
 * <p>Keys are project-root-relative, the same as {@link LiquibaseChangelogInspector}. Wire
 * {@code suppliers::status} and {@code suppliers::history} as the reader's scoped suppliers.
 */
public class LiquibaseStatusSuppliers {

  static final String CHECKSUM_ALGORITHM = "LIQUIBASE";

  private final LiquibaseCommandRunner runner;

  public LiquibaseStatusSuppliers(LiquibaseCommandRunner runner) {
    this.runner = Objects.requireNonNull(runner, "runner is required");
  }

  public List<ChangesetStatus> status(ConnectionId connectionId, String trackingTableName) {
    OperationType type = typeFor(trackingTableName);
    return runner.run(connectionId, type, type.trackingTable(), type.lockTable(), operation -> {
      List<RanChangeSet> applied = appliedOldestFirst(operation);
      List<ChangesetStatus> statuses = new ArrayList<>();
      Set<ChangesetKey> appliedKeys = new HashSet<>();
      for (RanChangeSet ran : applied) {
        ChangesetKey key = key(ran);
        appliedKeys.add(key);
        ChangesetState state = ran.getExecType() == ChangeSet.ExecType.FAILED ? ChangesetState.FAILED : ChangesetState.DEPLOYED;
        statuses.add(new ChangesetStatus(key, checksum(ran.getLastCheckSum()), state));
      }
      DatabaseChangeLog changeLog = ChangeLogParserFactory.getInstance()
          .getParser(operation.changelogFile(), operation.resourceAccessor())
          .parse(operation.changelogFile(), new ChangeLogParameters(operation.database()), operation.resourceAccessor());
      for (ChangeSet changeSet : changeLog.getChangeSets()) {
        ChangesetKey key = LiquibaseChangelogInspector.key(changeSet);
        if (!appliedKeys.contains(key)) {
          statuses.add(new ChangesetStatus(
              key, checksum(changeSet.generateCheckSum(liquibase.ChecksumVersion.latest())), ChangesetState.PENDING));
        }
      }
      return List.copyOf(statuses);
    });
  }

  public List<HistoryEntry> history(ConnectionId connectionId, String trackingTableName) {
    OperationType type = typeFor(trackingTableName);
    return runner.run(connectionId, type, type.trackingTable(), type.lockTable(), operation -> {
      List<RanChangeSet> applied = appliedOldestFirst(operation);
      List<HistoryEntry> history = new ArrayList<>(applied.size());
      for (int index = applied.size() - 1; index >= 0; index--) {
        RanChangeSet ran = applied.get(index);
        history.add(new HistoryEntry(
            ran.getDeploymentId(),
            ran.getDateExecuted() == null ? null : ran.getDateExecuted().toInstant(),
            0L,
            key(ran),
            checksum(ran.getLastCheckSum()),
            ran.getTag()
        ));
      }
      return List.copyOf(history);
    });
  }

  static OperationType typeFor(String trackingTableName) {
    return ChangelogRoots.DML_TRACKING_TABLE.equals(trackingTableName) ? OperationType.DML_UPDATE : OperationType.DDL_UPDATE;
  }

  private static List<RanChangeSet> appliedOldestFirst(LiquibaseCommandRunner.PreparedOperation operation)
      throws Exception {
    List<RanChangeSet> applied = new ArrayList<>(
        ChangeLogHistoryServiceFactory.getInstance().getChangeLogService(operation.database()).getRanChangeSets());
    applied.sort(Comparator.comparing(RanChangeSet::getDateExecuted, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparing(RanChangeSet::getOrderExecuted, Comparator.nullsFirst(Comparator.naturalOrder())));
    return applied;
  }

  private static ChangesetKey key(RanChangeSet ran) {
    return new ChangesetKey(Path.of(DatabaseChangeLog.normalizePath(ran.getChangeLog())), ran.getAuthor(), ran.getId());
  }

  private static Checksum checksum(CheckSum checkSum) {
    return checkSum == null ? null : new Checksum(CHECKSUM_ALGORITHM, checkSum.toString());
  }
}
