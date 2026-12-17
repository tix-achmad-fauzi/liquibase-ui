package io.github.liquibaseui.engine.liquibase.execution;

import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import liquibase.change.Change;
import liquibase.changelog.ChangeLogHistoryServiceFactory;
import liquibase.changelog.ChangeLogParameters;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.changelog.RanChangeSet;
import liquibase.command.core.RollbackCommandStep;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.RollbackCountSqlCommandStep;
import liquibase.command.core.RollbackSqlCommandStep;
import liquibase.command.core.RollbackToDateCommandStep;
import liquibase.command.core.RollbackToDateSqlCommandStep;
import liquibase.database.Database;
import liquibase.parser.ChangeLogParserFactory;

/**
 * Rollback planning against the DDL changelog (docs/v7/TECH.md §9.3): which applied changesets a
 * rollback target covers, whether each has a usable rollback, and the {@code rollback-sql} preview.
 * Applied changesets are read through Liquibase's history service, never by SQL against the
 * tracking table.
 */
public class LiquibaseRollbackAdapter
    implements RollbackService.RollbackCandidateReader, RollbackService.RollbackPreviewGenerator {

  private final LiquibaseCommandRunner runner;

  public LiquibaseRollbackAdapter(LiquibaseCommandRunner runner) {
    this.runner = Objects.requireNonNull(runner, "runner is required");
  }

  @Override
  public List<RollbackCandidate> read(ConnectionId connectionId, RollbackTarget target) {
    Objects.requireNonNull(target, "target is required");
    OperationType type = target.selector().operationType();
    return runner.run(connectionId, type, type.trackingTable(), type.lockTable(), operation -> {
      Database database = operation.database();
      List<RanChangeSet> applied = new ArrayList<>(
          ChangeLogHistoryServiceFactory.getInstance().getChangeLogService(database).getRanChangeSets());
      applied.sort(Comparator.comparing(RanChangeSet::getDateExecuted, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(RanChangeSet::getOrderExecuted, Comparator.nullsFirst(Comparator.naturalOrder())));
      List<RanChangeSet> covered = covered(applied, target);
      DatabaseChangeLog changeLog = ChangeLogParserFactory.getInstance()
          .getParser(operation.changelogFile(), operation.resourceAccessor())
          .parse(operation.changelogFile(), new ChangeLogParameters(database), operation.resourceAccessor());
      List<RollbackCandidate> candidates = new ArrayList<>();
      for (RanChangeSet ran : covered) {
        candidates.add(candidate(ran, changeLog.getChangeSet(ran), database));
      }
      return List.copyOf(candidates);
    });
  }

  @Override
  public String generate(ConnectionId connectionId, RollbackTarget target) {
    Objects.requireNonNull(target, "target is required");
    OperationType type = target.selector().operationType();
    return runner.run(connectionId, type, type.trackingTable(), type.lockTable(), operation -> switch (target.selector()) {
      case TAG -> LiquibaseCommandRunner.captureSql(operation, RollbackSqlCommandStep.COMMAND_NAME,
          command -> command.addArgumentValue(RollbackCommandStep.TAG_ARG, target.tag()));
      case COUNT -> LiquibaseCommandRunner.captureSql(operation, RollbackCountSqlCommandStep.COMMAND_NAME,
          command -> command.addArgumentValue(RollbackCountCommandStep.COUNT_ARG, target.count()));
      case DATE -> LiquibaseCommandRunner.captureSql(operation, RollbackToDateSqlCommandStep.COMMAND_NAME,
          command -> command.addArgumentValue(RollbackToDateCommandStep.DATE_ARG, Date.from(target.dateUtc())));
    });
  }

  /** Applied changesets (oldest first) that the target rolls back, newest first. */
  static List<RanChangeSet> covered(List<RanChangeSet> appliedOldestFirst, RollbackTarget target) {
    List<RanChangeSet> covered = new ArrayList<>();
    switch (target.selector()) {
      case TAG -> {
        boolean tagSeen = false;
        for (RanChangeSet ran : appliedOldestFirst) {
          if (tagSeen) {
            covered.add(ran);
          }
          if (target.tag().equalsIgnoreCase(ran.getTag())) {
            tagSeen = true;
            covered.clear();
          }
        }
        if (!tagSeen) {
          throw new CoreException(ErrorCode.VALIDATION_FAILED, "Tag not found in the changelog history: " + target.tag());
        }
      }
      case COUNT -> {
        int from = Math.max(0, appliedOldestFirst.size() - target.count());
        covered.addAll(appliedOldestFirst.subList(from, appliedOldestFirst.size()));
      }
      case DATE -> {
        Date cutoff = Date.from(target.dateUtc());
        for (RanChangeSet ran : appliedOldestFirst) {
          if (ran.getDateExecuted() != null && ran.getDateExecuted().after(cutoff)) {
            covered.add(ran);
          }
        }
      }
    }
    Collections.reverse(covered);
    return covered;
  }

  private static RollbackCandidate candidate(RanChangeSet ran, ChangeSet changeSet, Database database) {
    String identifier = ran.getChangeLog() + "::" + ran.getId() + "::" + ran.getAuthor();
    if (changeSet == null) {
      return new RollbackCandidate(identifier, false, false);
    }
    List<Change> explicitRollback = changeSet.getRollback().getChanges();
    if (!explicitRollback.isEmpty()) {
      boolean supported = explicitRollback.stream().allMatch(change -> change.supports(database));
      return new RollbackCandidate(identifier, true, supported);
    }
    boolean automatic = changeSet.getChanges().stream().allMatch(change -> change.supportsRollback(database));
    return new RollbackCandidate(identifier, automatic, automatic);
  }
}
