package io.github.liquibaseui.app.view.overview;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What the Overview read from one environment: its connection for the logical database, the live
 * statuses and history rows, or why it is unavailable (no connection, or a typed read error).
 *
 * @param statuses empty when the environment could not be read
 * @param failure  the typed error of a failed read; empty with no statuses means "no connection"
 */
record EnvironmentStatus(
    Environment environment,
    Optional<DatabaseConnection> connection,
    Optional<List<ChangesetStatus>> statuses,
    Map<ChangesetKey, HistoryEntry> history,
    Optional<ErrorCode> failure
) {

  EnvironmentStatus {
    history = Map.copyOf(history);
  }

  static EnvironmentStatus unavailable(
      Environment environment,
      Optional<DatabaseConnection> connection,
      Optional<ErrorCode> failure
  ) {
    return new EnvironmentStatus(environment, connection, Optional.empty(), Map.of(), failure);
  }

  boolean available() {
    return statuses.isPresent();
  }

  /** The database's own row for this changeset (applied or failed), if it has one. */
  Optional<ChangesetStatus> status(ChangesetKey key) {
    return statuses.flatMap(list -> list.stream()
        .filter(value -> value.key().equals(key))
        .filter(value -> value.deployed() || value.state() == ChangesetState.FAILED)
        .findFirst());
  }

  Optional<HistoryEntry> historyOf(ChangesetKey key) {
    return Optional.ofNullable(history.get(key));
  }

  Optional<Instant> lastDeployment() {
    return history.values().stream().map(HistoryEntry::executedAt).filter(Objects::nonNull)
        .max(Comparator.naturalOrder());
  }
}
