package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public class StatusService {

  private final DatabaseStateReader databaseStateReader;

  public StatusService(DatabaseStateReader databaseStateReader) {
    this.databaseStateReader = Objects.requireNonNull(databaseStateReader, "databaseStateReader is required");
  }

  public List<DatabaseStateReader.ChangesetStatus> status(ConnectionId connectionId) {
    return databaseStateReader.status(connectionId);
  }

  /**
   * Statuses read from {@code trackingTableName}, for example {@code DATABASECHANGELOG_DML} for the
   * data fixes of a logical database.
   */
  public List<DatabaseStateReader.ChangesetStatus> status(ConnectionId connectionId, String trackingTableName) {
    Objects.requireNonNull(trackingTableName, "trackingTableName is required");
    return databaseStateReader.status(connectionId, trackingTableName);
  }

  public List<DatabaseStateReader.HistoryEntry> history(ConnectionId connectionId, int limit) {
    return databaseStateReader.history(connectionId, limit);
  }

  /** The distinct tags on the connection's DDL history, newest first. */
  public List<String> tags(ConnectionId connectionId) {
    return history(connectionId, Integer.MAX_VALUE).stream()
        .filter(entry -> entry.tag() != null && !entry.tag().isBlank())
        .sorted(Comparator.comparing(DatabaseStateReader.HistoryEntry::executedAt,
            Comparator.nullsLast(Comparator.reverseOrder())))
        .map(DatabaseStateReader.HistoryEntry::tag)
        .distinct()
        .toList();
  }

  public List<DatabaseStateReader.ChangesetStatus> pending(ConnectionId connectionId) {
    return status(connectionId).stream()
        .filter(value -> value.state() == io.github.liquibaseui.core.domain.changelog.ChangesetState.PENDING)
        .collect(Collectors.toUnmodifiableList());
  }

  public List<DatabaseStateReader.ChangesetStatus> applied(ConnectionId connectionId) {
    return status(connectionId).stream()
        .filter(value -> value.state() == io.github.liquibaseui.core.domain.changelog.ChangesetState.DEPLOYED)
        .collect(Collectors.toUnmodifiableList());
  }
}
