package io.github.liquibaseui.engine.liquibase.status;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public class LiquibaseDatabaseStateReader implements DatabaseStateReader {

  @FunctionalInterface
  public interface ScopedStatusSupplier {
    List<ChangesetStatus> apply(ConnectionId connectionId, String trackingTableName);
  }

  @FunctionalInterface
  public interface ScopedHistorySupplier {
    List<HistoryEntry> apply(ConnectionId connectionId, String trackingTableName);
  }

  private final Function<ConnectionId, List<ChangesetStatus>> statusSupplier;
  private final Function<ConnectionId, List<HistoryEntry>> historySupplier;
  private final ScopedStatusSupplier scopedStatusSupplier;
  private final ScopedHistorySupplier scopedHistorySupplier;

  public LiquibaseDatabaseStateReader(
      Function<ConnectionId, List<ChangesetStatus>> statusSupplier,
      Function<ConnectionId, List<HistoryEntry>> historySupplier
  ) {
    this(
        statusSupplier,
        historySupplier,
        (connectionId, trackingTable) -> statusSupplier.apply(connectionId),
        (connectionId, trackingTable) -> historySupplier.apply(connectionId)
    );
  }

  public LiquibaseDatabaseStateReader(
      Function<ConnectionId, List<ChangesetStatus>> statusSupplier,
      Function<ConnectionId, List<HistoryEntry>> historySupplier,
      ScopedStatusSupplier scopedStatusSupplier,
      ScopedHistorySupplier scopedHistorySupplier
  ) {
    this.statusSupplier = Objects.requireNonNull(statusSupplier, "statusSupplier is required");
    this.historySupplier = Objects.requireNonNull(historySupplier, "historySupplier is required");
    this.scopedStatusSupplier = Objects.requireNonNull(scopedStatusSupplier, "scopedStatusSupplier is required");
    this.scopedHistorySupplier = Objects.requireNonNull(scopedHistorySupplier, "scopedHistorySupplier is required");
  }

  @Override
  public List<ChangesetStatus> status(ConnectionId connectionId) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    return List.copyOf(statusSupplier.apply(connectionId));
  }

  @Override
  public List<HistoryEntry> history(ConnectionId connectionId, int limit) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1");
    }
    return historySupplier.apply(connectionId).stream()
        .limit(limit)
        .toList();
  }

  @Override
  public List<ChangesetStatus> status(ConnectionId connectionId, String trackingTableName) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(trackingTableName, "trackingTableName is required");
    return List.copyOf(scopedStatusSupplier.apply(connectionId, trackingTableName));
  }

  @Override
  public List<HistoryEntry> history(ConnectionId connectionId, int limit, String trackingTableName) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(trackingTableName, "trackingTableName is required");
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1");
    }
    return scopedHistorySupplier.apply(connectionId, trackingTableName).stream()
        .limit(limit)
        .toList();
  }
}
