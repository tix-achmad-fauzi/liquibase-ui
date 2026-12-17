package io.github.liquibaseui.app.view.datafixes;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.StatusService;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Reads the free-running DML changesets of a logical database and their state on one target
 * connection ({@code DATABASECHANGELOG_DML}). No promotion state is consulted (FR-09). Blocking:
 * call {@link #load} from a {@code BackgroundTasks} lambda.
 */
final class DataFixLoader {

  /** Changelog parsing does not touch a database; the inspector port still takes a connection id. */
  private static final ConnectionId NO_CONNECTION = new ConnectionId(new UUID(0, 0));
  static final String TRACKING_TABLE = OperationType.DML_UPDATE.trackingTable();

  private final ChangelogService changelogService;
  private final StatusService statusService;

  DataFixLoader(ChangelogService changelogService, StatusService statusService) {
    this.changelogService = Objects.requireNonNull(changelogService, "changelogService is required");
    this.statusService = Objects.requireNonNull(statusService, "statusService is required");
  }

  /** A data fix's state on the target. */
  enum State {
    PENDING,
    APPLIED,
    FAILED
  }

  /** One data fix in changelog order. */
  record Row(NormalizedChangeset changeset, State state) {

    Row {
      Objects.requireNonNull(changeset, "changeset is required");
      Objects.requireNonNull(state, "state is required");
    }

    boolean pending() {
      return state == State.PENDING;
    }
  }

  List<Row> load(Path root, Path dmlChangelog, ConnectionId target) {
    List<NormalizedChangeset> changesets = changelogService.list(NO_CONNECTION, root, dmlChangelog);
    Map<ChangesetKey, ChangesetState> states = new HashMap<>();
    for (ChangesetStatus status : statusService.status(target, TRACKING_TABLE)) {
      states.put(status.key(), status.state());
    }
    return changesets.stream().map(changeset -> new Row(changeset, state(states.get(changeset.key())))).toList();
  }

  /**
   * Any recorded execution counts as run, as for Liquibase: only an absent or {@code PENDING} entry
   * is pending.
   */
  private static State state(ChangesetState recorded) {
    if (recorded == null || recorded == ChangesetState.PENDING || recorded == ChangesetState.NOT_DEPLOYED) {
      return State.PENDING;
    }
    return recorded == ChangesetState.FAILED ? State.FAILED : State.APPLIED;
  }
}
