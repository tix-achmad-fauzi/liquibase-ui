package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import java.util.List;

public interface DatabaseStateReader {

  List<ChangesetStatus> status(ConnectionId connectionId);

  List<HistoryEntry> history(ConnectionId connectionId, int limit);

  default List<ChangesetStatus> status(ConnectionId connectionId, String trackingTableName) {
    return status(connectionId);
  }

  default List<HistoryEntry> history(ConnectionId connectionId, int limit, String trackingTableName) {
    return history(connectionId, limit);
  }

  record ChangesetStatus(ChangesetKey key, Checksum checksum, ChangesetState state) {
  }

  record HistoryEntry(
      String deploymentId,
      Instant executedAt,
      long executionMillis,
      ChangesetKey key,
      Checksum checksum
  ) {
  }
}
