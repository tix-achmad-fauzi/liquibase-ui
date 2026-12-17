package io.github.liquibaseui.app.view.promote;

import io.github.liquibaseui.app.view.promote.GateRows.GateRow;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.PromotionGateResult;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.PromotionGateService;
import io.github.liquibaseui.core.service.StatusService;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Evaluates the promotion gate for one target environment of a logical database (mockup 3, AC14).
 * Blocking (changelog parse plus two live status reads): call {@link #load} from a
 * {@code BackgroundTasks} lambda.
 *
 * <p>The predecessor is the nearest lower-ranked environment ({@code EnvironmentService}); the
 * lowest rank has none and no gate. A predecessor without a connection for this logical database,
 * or one that cannot be read, blocks promotion ({@code PREDECESSOR_UNREADABLE}) without failing the
 * page. A failure to read the changelog or the target itself is raised as its typed error.
 */
final class PromoteLoader {

  /** Changelog parsing does not touch a database; the inspector port still takes a connection id. */
  private static final ConnectionId NO_CONNECTION = new ConnectionId(new UUID(0, 0));
  private static final Logger LOG = LoggerFactory.getLogger(PromoteLoader.class);

  private final ChangelogService changelogService;
  private final StatusService statusService;
  private final PromotionGateService promotionGateService;
  private final EnvironmentService environmentService;

  PromoteLoader(
      ChangelogService changelogService,
      StatusService statusService,
      PromotionGateService promotionGateService,
      EnvironmentService environmentService
  ) {
    this.changelogService = Objects.requireNonNull(changelogService, "changelogService is required");
    this.statusService = Objects.requireNonNull(statusService, "statusService is required");
    this.promotionGateService = Objects.requireNonNull(promotionGateService, "promotionGateService is required");
    this.environmentService = Objects.requireNonNull(environmentService, "environmentService is required");
  }

  /** A promotion target: an environment with a connection for the logical database. */
  record Target(Environment environment, DatabaseConnection connection) {
  }

  /** The predecessor environment and, when it has one, its connection for the logical database. */
  record Predecessor(Environment environment, Optional<DatabaseConnection> connection) {
  }

  /** The evaluated gate and its rows. {@code gate} is empty when the predecessor could not be read. */
  record Model(
      Target target,
      Optional<Predecessor> predecessor,
      List<NormalizedChangeset> changesets,
      Optional<PromotionGateResult> gate,
      Optional<ErrorCode> predecessorFailure,
      Optional<String> overrideReason,
      List<GateRow> rows
  ) {

    /**
     * Changesets a promotion applies now: the gate's eligible pending changesets. A gap or drift
     * blocks only what follows it, so the contiguous prefix before it stays promotable (v2 TECH §3.3,
     * unchanged in v7); 0 when nothing is promotable (Promote is disabled then).
     */
    int promotableCount() {
      return gate.map(PromotionGateResult::eligibleCount).orElse(0);
    }

    /** The boundary changeset id of a blocked gate, if any. */
    Optional<String> blockedAt() {
      return gate.filter(result -> !result.allowed())
          .flatMap(result -> result.evidence().keySet().stream().findFirst())
          .map(key -> key.id());
    }

    boolean overridable() {
      return overrideReason.isEmpty() && gate.map(GateRows::overridable).orElse(false);
    }
  }

  /** The environments, by rank, that have a connection for {@code logicalDatabase}. Not blocking. */
  List<Target> targets(Project project, LogicalDatabase logicalDatabase) {
    return environmentService.orderedByRank(project).stream()
        .flatMap(environment -> connection(project, logicalDatabase, environment)
            .map(connection -> new Target(environment, connection)).stream())
        .toList();
  }

  /** The selected connection's target when there is one, otherwise the first gated environment. */
  Target defaultTarget(Project project, LogicalDatabase logicalDatabase, List<Target> available,
      Optional<ConnectionId> selected) {
    return available.stream()
        .filter(target -> selected.filter(target.connection().id()::equals).isPresent())
        .findFirst()
        .or(() -> available.stream()
            .filter(target -> predecessor(project, logicalDatabase, target).isPresent())
            .findFirst())
        .orElse(available.getFirst());
  }

  /** The predecessor of {@code target}, if any. Not blocking. */
  Optional<Predecessor> predecessor(Project project, LogicalDatabase logicalDatabase, Target target) {
    return environmentService.predecessor(project, target.environment().id())
        .map(environment -> new Predecessor(environment, connection(project, logicalDatabase, environment)));
  }

  /**
   * Evaluates the gate for {@code target}; with {@code overrideReason} (20–1000 characters, checked
   * by the caller) the gate's override is requested.
   */
  Model load(Project project, Path root, LogicalDatabase logicalDatabase, Target target, Optional<String> overrideReason) {
    List<NormalizedChangeset> changesets =
        changelogService.list(NO_CONNECTION, root, logicalDatabase.changelogs().ddlRoot());
    List<ChangesetStatus> targetStatuses = statusService.status(target.connection().id());
    Optional<Predecessor> predecessor = predecessor(project, logicalDatabase, target);

    List<ChangesetStatus> predecessorStatuses = List.of();
    Optional<ErrorCode> predecessorFailure = Optional.empty();
    if (predecessor.isPresent()) {
      try {
        predecessorStatuses = readPredecessor(predecessor.get());
      } catch (CoreException exception) {
        LOG.warn("Promote: predecessor {} unreadable ({})", predecessor.get().environment().name(), exception.getCode());
        predecessorFailure = Optional.of(ErrorCode.PREDECESSOR_UNREADABLE);
      } catch (RuntimeException exception) {
        LOG.warn("Promote: predecessor {} unreadable ({})", predecessor.get().environment().name(),
            exception.getClass().getName());
        predecessorFailure = Optional.of(ErrorCode.PREDECESSOR_UNREADABLE);
      }
    }

    Optional<PromotionGateResult> gate = predecessorFailure.isPresent()
        ? Optional.empty()
        : Optional.of(promotionGateService.evaluate(changesets, predecessorStatuses, targetStatuses,
            predecessor.isEmpty(), overrideReason.isPresent(), overrideReason.orElse(null)));
    List<GateRow> rows = GateRows.rows(new GateRows.Input(changesets, targetStatuses, predecessorStatuses, gate,
        target.connection().name(), predecessor.map(value -> value.connection()
            .map(DatabaseConnection::name).orElse(value.environment().name()))));
    return new Model(target, predecessor, changesets, gate, predecessorFailure, overrideReason, rows);
  }

  private List<ChangesetStatus> readPredecessor(Predecessor predecessor) {
    DatabaseConnection connection = predecessor.connection().orElseThrow(() -> new CoreException(
        ErrorCode.PREDECESSOR_UNREADABLE, "predecessor has no connection for this logical database"));
    return statusService.status(connection.id());
  }

  private static Optional<DatabaseConnection> connection(Project project, LogicalDatabase logicalDatabase,
      Environment environment) {
    return project.connections().stream()
        .filter(value -> value.logicalDatabaseId().equals(logicalDatabase.id()))
        .filter(value -> value.environmentId().equals(environment.id()))
        .findFirst();
  }
}
