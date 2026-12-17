package io.github.liquibaseui.app.view.datafixes;

import io.github.liquibaseui.app.view.datafixes.DataFixLoader.Row;
import java.util.List;
import java.util.Objects;

/**
 * Which data fixes a run applies (docs/v7/TECH.md §15, Task 23). Liquibase OSS runs the next pending
 * changesets in changelog order ({@code update-count}); it cannot run hand-picked ones. So a
 * selection is always the first {@link #count()} pending fixes: ticking a fix also selects every
 * pending fix before it, unticking one also deselects every fix after it. What is shown selected is
 * exactly what runs.
 */
final class DataFixSelection {

  private final List<Row> pending;
  private int count;

  DataFixSelection(List<Row> rows) {
    Objects.requireNonNull(rows, "rows are required");
    this.pending = rows.stream().filter(Row::pending).toList();
  }

  static DataFixSelection empty() {
    return new DataFixSelection(List.of());
  }

  void set(Row row, boolean selected) {
    int index = pending.indexOf(Objects.requireNonNull(row, "row is required"));
    if (index < 0) {
      throw new IllegalArgumentException("Only a pending data fix can be selected: " + row.changeset().key());
    }
    count = selected ? Math.max(count, index + 1) : Math.min(count, index);
  }

  boolean isSelected(Row row) {
    int index = pending.indexOf(row);
    return index >= 0 && index < count;
  }

  /** The number of next pending fixes a run applies. */
  int count() {
    return count;
  }

  int pendingCount() {
    return pending.size();
  }
}
