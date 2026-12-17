package io.github.liquibaseui.app.view.rollback;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidate;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidateSql;
import io.github.liquibaseui.core.service.StatusService;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the applied DDL changesets of one connection and the scope a rollback target covers.
 * Both come from core services (Liquibase's history service in the engine), never from SQL against
 * the tracking table. Blocking: call {@link #load} from a {@code BackgroundTasks} lambda.
 */
final class RollbackScopeLoader {

  private static final String SEPARATOR = "::";

  private final StatusService statusService;
  private final RollbackService rollbackService;

  /** Plans the rollback of {@code target}; blocking, so call it from the panel's planner. */
  OperationPlan plan(ConnectionId connectionId, RollbackTarget target) {
    return switch (target.selector()) {
      case TAG -> rollbackService.planByTag(connectionId, target.tag());
      case COUNT -> rollbackService.planByCount(connectionId, target.count());
      case DATE -> rollbackService.planByDate(connectionId, target.dateUtc());
    };
  }

  RollbackScopeLoader(StatusService statusService, RollbackService rollbackService) {
    this.statusService = Objects.requireNonNull(statusService, "statusService is required");
    this.rollbackService = Objects.requireNonNull(rollbackService, "rollbackService is required");
  }

  /** One applied changeset; {@code candidate} is set when the rollback target covers it. */
  record Row(ChangesetKey key, RollbackCandidate candidate) {

    Row {
      Objects.requireNonNull(key, "key is required");
    }

    boolean inScope() {
      return candidate != null;
    }
  }

  /**
   * Applied changesets newest first: the scoped ones (in rollback order) followed by the untouched
   * ones. Without a target nothing is in scope.
   */
  List<Row> load(ConnectionId connectionId, Optional<RollbackTarget> target) {
    List<ChangesetKey> appliedNewestFirst = new ArrayList<>();
    for (ChangesetStatus status : statusService.status(connectionId)) {
      if (applied(status.state())) {
        appliedNewestFirst.addFirst(status.key());
      }
    }
    List<RollbackCandidate> scope = target.map(value -> rollbackService.scope(connectionId, value)).orElse(List.of());
    List<Row> rows = new ArrayList<>(appliedNewestFirst.size());
    Set<String> scoped = new HashSet<>();
    for (RollbackCandidate candidate : scope) {
      ChangesetKey key = appliedNewestFirst.stream()
          .filter(applied -> identifier(applied).equals(normalized(candidate.identifier())))
          .findFirst()
          .orElseGet(() -> keyOf(candidate.identifier()));
      scoped.add(identifier(key));
      rows.add(new Row(key, candidate));
    }
    for (ChangesetKey key : appliedNewestFirst) {
      if (!scoped.contains(identifier(key))) {
        rows.add(new Row(key, null));
      }
    }
    return List.copyOf(rows);
  }

  /**
   * The rollback SQL (or per-row error) of every scoped changeset, keyed by {@link #identifier}.
   * Blocking and slower than {@link #load}: the view renders the rows first and calls this after.
   */
  Map<String, RollbackCandidateSql> loadSql(ConnectionId connectionId, RollbackTarget target) {
    Map<String, RollbackCandidateSql> sql = new HashMap<>();
    for (RollbackCandidateSql entry : rollbackService.scopeWithSql(connectionId, target)) {
      sql.put(identifier(keyOf(entry.candidate().identifier())), entry);
    }
    return Map.copyOf(sql);
  }

  /** Recorded in the tracking table: deployed (possibly drifted) or failed. */
  private static boolean applied(ChangesetState state) {
    return state != ChangesetState.PENDING && state != ChangesetState.NOT_DEPLOYED;
  }

  /** The engine's candidate identifier form, {@code changelog::id::author}. */
  static String identifier(ChangesetKey key) {
    return normalizedPath(key.path().toString()) + SEPARATOR + key.id() + SEPARATOR + key.author();
  }

  private static String normalized(String identifier) {
    int first = identifier.indexOf(SEPARATOR);
    return first < 0 ? identifier : normalizedPath(identifier.substring(0, first)) + identifier.substring(first);
  }

  /** Same project-relative form as the status keys: forward slashes, no classpath prefix or leading slash. */
  private static String normalizedPath(String path) {
    String normalized = path.replace('\\', '/');
    if (normalized.startsWith("classpath:")) {
      normalized = normalized.substring("classpath:".length());
    }
    while (normalized.startsWith("/")) {
      normalized = normalized.substring(1);
    }
    return normalized;
  }

  /** A key for a scoped changeset that the status list does not show (kept visible, never hidden). */
  static ChangesetKey keyOf(String identifier) {
    int first = identifier.indexOf(SEPARATOR);
    int last = identifier.lastIndexOf(SEPARATOR);
    if (first < 0 || first == last) {
      return new ChangesetKey(Path.of(""), "?", identifier);
    }
    return new ChangesetKey(Path.of(normalizedPath(identifier.substring(0, first))),
        identifier.substring(last + SEPARATOR.length()), identifier.substring(first + SEPARATOR.length(), last));
  }
}
