package io.github.liquibaseui.engine.liquibase.status;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public class LiquibaseDatabaseStateReader implements DatabaseStateReader {

  private final Function<ConnectionId, List<ChangesetStatus>> statusSupplier;
  private final Function<ConnectionId, List<HistoryEntry>> historySupplier;

  public LiquibaseDatabaseStateReader(
      Function<ConnectionId, List<ChangesetStatus>> statusSupplier,
      Function<ConnectionId, List<HistoryEntry>> historySupplier
  ) {
    this.statusSupplier = Objects.requireNonNull(statusSupplier, "statusSupplier is required");
    this.historySupplier = Objects.requireNonNull(historySupplier, "historySupplier is required");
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
}
