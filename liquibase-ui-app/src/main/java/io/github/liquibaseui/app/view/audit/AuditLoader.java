package io.github.liquibaseui.app.view.audit;

import io.github.liquibaseui.app.presentation.AuditExportFormatter;
import io.github.liquibaseui.app.presentation.AuditExportFormatter.ConnectionLabel;
import io.github.liquibaseui.app.presentation.AuditRowView;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository.AuditEvent;
import io.github.liquibaseui.core.service.AuditService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reads the most recent audit events of a logical database's connections through
 * {@link AuditService#findByConnection}, merges them newest first and caps them at
 * {@link #WINDOW} (docs/v7/TECH.md §15, Task 26). The audit store is H2 over JDBC, so this is
 * blocking: call {@link #load} from a {@code BackgroundTasks} lambda, never on a request thread.
 */
final class AuditLoader {

  /** The most events the screen loads, shows and exports at once. */
  static final int WINDOW = 500;

  private static final Comparator<AuditEvent> NEWEST_FIRST = Comparator
      .comparing(AuditEvent::occurredAt)
      .thenComparingInt(AuditEvent::eventSequence)
      .reversed();

  private final AuditService auditService;

  AuditLoader(AuditService auditService) {
    this.auditService = Objects.requireNonNull(auditService, "auditService is required");
  }

  /** Redacted rows, newest first; {@code capped} when older events exist beyond the window. */
  record Result(List<AuditRowView> rows, boolean capped) {

    Result {
      rows = List.copyOf(rows);
    }
  }

  /** {@code labels} names each connection to read; its project/environment/connection names fill the rows. */
  Result load(Map<ConnectionId, ConnectionLabel> labels) {
    Objects.requireNonNull(labels, "labels are required");
    List<AuditEvent> events = new ArrayList<>();
    for (ConnectionId connectionId : labels.keySet()) {
      events.addAll(auditService.findByConnection(connectionId, WINDOW + 1));
    }
    events.sort(NEWEST_FIRST);
    boolean capped = events.size() > WINDOW;
    List<AuditEvent> window = capped ? events.subList(0, WINDOW) : events;
    return new Result(AuditExportFormatter.toRows(window, labels), capped);
  }
}
