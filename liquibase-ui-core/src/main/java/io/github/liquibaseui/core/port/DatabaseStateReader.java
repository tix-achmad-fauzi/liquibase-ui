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

  /**
   * One changeset of a connection: applied ones ({@code DEPLOYED}, database checksum, or
   * {@code FAILED}) and changelog changesets not yet applied ({@code PENDING}, changelog checksum).
   */
  record ChangesetStatus(ChangesetKey key, Checksum checksum, ChangesetState state) {

    /** Whether the database records this changeset as applied. */
    public boolean deployed() {
      return state == ChangesetState.DEPLOYED || state == ChangesetState.CHECKSUM_DRIFT;
    }
  }

  /** One applied changeset. {@code tag} is null when the changeset carries no tag. */
  record HistoryEntry(
      String deploymentId,
      Instant executedAt,
      long executionMillis,
      ChangesetKey key,
      Checksum checksum,
      String tag
  ) {

    public HistoryEntry(String deploymentId, Instant executedAt, long executionMillis, ChangesetKey key,
        Checksum checksum) {
      this(deploymentId, executedAt, executionMillis, key, checksum, null);
    }
  }
}
