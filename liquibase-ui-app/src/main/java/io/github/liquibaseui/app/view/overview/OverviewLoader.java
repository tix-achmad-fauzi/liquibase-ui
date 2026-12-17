package io.github.liquibaseui.app.view.overview;

import io.github.liquibaseui.app.presentation.MatrixRowMapper;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.overview.MatrixSnapshot;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.OverviewService;
import io.github.liquibaseui.core.service.PromotionGateService;
import io.github.liquibaseui.core.service.StatusService;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

/**
 * Builds the Overview of one logical database (docs/v7/PRD.md FR-V7-09, AC11). Blocking: it is called
 * from a {@code BackgroundTasks} lambda.
 *
 * <ol>
 *   <li>Changesets of the DDL changelog, in changelog order ({@link ChangelogService}).</li>
 *   <li>For every environment, its connection for this logical database, then the live
 *       {@code DATABASECHANGELOG} statuses and history ({@link StatusService}). Environments are read in
 *       parallel; one that has no connection or cannot be read is reported as unavailable and does
 *       not fail the others.</li>
 *   <li>Gate blocking per environment against its predecessor ({@link PromotionGateService}), from
 *       the statuses already read.</li>
 *   <li>The matrix ({@link OverviewService#snapshot}) and its display rows ({@link MatrixRowMapper}).</li>
 * </ol>
 */
final class OverviewLoader {

  /** History rows read per environment for the cell details and the last deployment time. */
  static final int HISTORY_LIMIT = 1000;

  /** Changelog parsing does not touch a database; the inspector port still takes a connection id. */
  private static final ConnectionId NO_CONNECTION = new ConnectionId(new UUID(0, 0));
  private static final Logger LOG = LoggerFactory.getLogger(OverviewLoader.class);

  private final ChangelogService changelogService;
  private final StatusService statusService;
  private final OverviewService overviewService;
  private final PromotionGateService promotionGateService;
  private final EnvironmentService environmentService;

  OverviewLoader(
      ChangelogService changelogService,
      StatusService statusService,
      OverviewService overviewService,
      PromotionGateService promotionGateService,
      EnvironmentService environmentService
  ) {
    this.changelogService = Objects.requireNonNull(changelogService, "changelogService is required");
    this.statusService = Objects.requireNonNull(statusService, "statusService is required");
    this.overviewService = Objects.requireNonNull(overviewService, "overviewService is required");
    this.promotionGateService = Objects.requireNonNull(promotionGateService, "promotionGateService is required");
    this.environmentService = Objects.requireNonNull(environmentService, "environmentService is required");
  }

  /**
   * The Overview, or the typed reason the DDL changelog could not be read (missing, invalid or
   * outside the project). That is a state of the project the page shows inline, not a passing error,
   * so no database is read then.
   */
  record Outcome(Optional<OverviewModel> model, Optional<ErrorCode> changelogFailure) {
  }

  Outcome load(Project project, Path root, LogicalDatabase logicalDatabase) {
    List<NormalizedChangeset> changesets;
    try {
      changesets = changelogService.list(NO_CONNECTION, root, logicalDatabase.changelogs().ddlRoot());
    } catch (CoreException exception) {
      LOG.warn("Overview: DDL changelog of {} unreadable ({})", logicalDatabase.name(), exception.getCode());
      return new Outcome(Optional.empty(), Optional.of(exception.getCode()));
    }
    List<Environment> environments = environmentService.orderedByRank(project);
    List<EnvironmentStatus> statuses = readAll(project, logicalDatabase, environments);

    Map<EnvironmentId, List<ChangesetStatus>> live = new HashMap<>();
    Map<EnvironmentId, Set<ChangesetKey>> failed = new HashMap<>();
    statuses.forEach(status -> status.statuses().ifPresent(list -> {
      live.put(status.environment().id(), list);
      failed.put(status.environment().id(), list.stream()
          .filter(value -> value.state() == ChangesetState.FAILED)
          .map(ChangesetStatus::key)
          .collect(Collectors.toSet()));
    }));
    MatrixSnapshot snapshot = overviewService.snapshot(logicalDatabase.id().value().toString(), changesets,
        environments, live, blockedByGate(changesets, statuses), failed);
    List<String> names = environments.stream().map(Environment::name).toList();
    return new Outcome(Optional.of(new OverviewModel(logicalDatabase, changesets, statuses,
        MatrixRowMapper.toRows(snapshot, names))), Optional.empty());
  }

  /** Reads every environment in parallel (virtual threads; the caller's security context is kept). */
  private List<EnvironmentStatus> readAll(Project project, LogicalDatabase logicalDatabase, List<Environment> environments) {
    try (ExecutorService parallel = new DelegatingSecurityContextExecutorService(
        Executors.newVirtualThreadPerTaskExecutor())) {
      List<Future<EnvironmentStatus>> futures = new ArrayList<>();
      for (Environment environment : environments) {
        Optional<DatabaseConnection> connection = project.connections().stream()
            .filter(value -> value.logicalDatabaseId().equals(logicalDatabase.id()))
            .filter(value -> value.environmentId().equals(environment.id()))
            .findFirst();
        futures.add(parallel.submit(() -> read(environment, connection)));
      }
      List<EnvironmentStatus> result = new ArrayList<>();
      for (int index = 0; index < futures.size(); index++) {
        result.add(await(futures.get(index), environments.get(index)));
      }
      return List.copyOf(result);
    }
  }

  private EnvironmentStatus read(Environment environment, Optional<DatabaseConnection> connection) {
    if (connection.isEmpty()) {
      return EnvironmentStatus.unavailable(environment, Optional.empty(), Optional.empty());
    }
    ConnectionId id = connection.get().id();
    try {
      List<ChangesetStatus> statuses = statusService.status(id);
      Map<ChangesetKey, HistoryEntry> history = statusService.history(id, HISTORY_LIMIT).stream()
          .collect(Collectors.toMap(HistoryEntry::key, Function.identity(), (first, later) -> later, LinkedHashMap::new));
      return new EnvironmentStatus(environment, connection, Optional.of(List.copyOf(statuses)), history, Optional.empty());
    } catch (CoreException exception) {
      LOG.warn("Overview: environment {} unavailable ({})", environment.name(), exception.getCode());
      return EnvironmentStatus.unavailable(environment, connection, Optional.of(exception.getCode()));
    } catch (RuntimeException exception) {
      LOG.warn("Overview: environment {} unavailable ({})", environment.name(), exception.getClass().getName());
      return EnvironmentStatus.unavailable(environment, connection, Optional.of(ErrorCode.UNEXPECTED_ENGINE_ERROR));
    }
  }

  private static EnvironmentStatus await(Future<EnvironmentStatus> future, Environment environment) {
    try {
      return future.get();
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Overview load interrupted", exception);
    } catch (ExecutionException exception) {
      return EnvironmentStatus.unavailable(environment, Optional.empty(), Optional.of(ErrorCode.UNEXPECTED_ENGINE_ERROR));
    }
  }

  /**
   * Changesets the promotion gate would block on each readable environment, judged against the
   * nearest lower-ranked environment (the lowest rank has none). Skipped when that predecessor
   * could not be read.
   */
  private Map<EnvironmentId, Set<ChangesetKey>> blockedByGate(
      List<NormalizedChangeset> changesets,
      List<EnvironmentStatus> byRank
  ) {
    Map<EnvironmentId, Set<ChangesetKey>> blocked = new HashMap<>();
    for (int index = 0; index < byRank.size(); index++) {
      EnvironmentStatus target = byRank.get(index);
      Optional<List<ChangesetStatus>> predecessor = index == 0
          ? Optional.of(List.of())
          : byRank.get(index - 1).statuses();
      if (target.statuses().isEmpty() || predecessor.isEmpty()) {
        continue;
      }
      blocked.put(target.environment().id(), Set.copyOf(promotionGateService.evaluate(
          changesets, predecessor.get(), target.statuses().get(), index == 0, false, null).blockedChangesets()));
    }
    return blocked;
  }
}
