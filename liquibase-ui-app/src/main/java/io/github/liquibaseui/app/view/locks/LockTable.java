package io.github.liquibaseui.app.view.locks;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.app.view.locks.LockLoader.Row;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.function.Consumer;

/**
 * The lock table of mockup 7 in a panel: Connection (mono), Locked (chip), Locked by, Lock granted
 * (mono), Held and Action. Action is a right-aligned danger-outline "Release lock…" button, shown
 * only while the connection is locked.
 */
class LockTable extends Composite<Panel> {

  private final Grid<Row> grid = new Grid<>();
  private final Consumer<Row> onRelease;
  private Instant inspectedAt;

  LockTable(Consumer<Row> onRelease) {
    this.onRelease = onRelease;
    grid.setId("locks-grid");
    grid.addClassName("lbui-table");
    grid.setAllRowsVisible(true);
    grid.addColumn(row -> row.connection().name()).setKey(LocksView.CONNECTION_COLUMN)
        .setHeader(getTranslation("locks.column.connection")).setAutoWidth(true)
        .setPartNameGenerator(row -> "lbui-mono-cell");
    grid.addColumn(new ComponentRenderer<>(this::stateChip)).setKey(LocksView.STATE_COLUMN)
        .setHeader(getTranslation("locks.column.locked")).setAutoWidth(true).setFlexGrow(0);
    grid.addColumn(this::lockedBy).setKey(LocksView.LOCKED_BY_COLUMN)
        .setHeader(getTranslation("locks.column.lockedBy")).setAutoWidth(true);
    grid.addColumn(this::granted).setKey(LocksView.GRANTED_COLUMN)
        .setHeader(getTranslation("locks.column.granted")).setAutoWidth(true)
        .setPartNameGenerator(row -> "lbui-mono-cell");
    grid.addColumn(this::held).setKey(LocksView.HELD_COLUMN)
        .setHeader(getTranslation("locks.column.held")).setAutoWidth(true);
    grid.addColumn(new ComponentRenderer<>(this::action)).setKey(LocksView.ACTION_COLUMN)
        .setHeader(getTranslation("locks.column.action")).setAutoWidth(true).setFlexGrow(0)
        .setPartNameGenerator(row -> "lbui-action-cell");
    getContent().add(grid);
  }

  void show(List<Row> rows, Instant inspectedAt) {
    this.inspectedAt = inspectedAt;
    grid.setItems(rows);
  }

  private Component stateChip(Row row) {
    String lock = row.lock() == null ? "unavailable" : row.locked() ? "locked" : "free";
    StatusChip chip = new StatusChip(switch (lock) {
      case "unavailable" -> StatusChip.Kind.UNAVAILABLE;
      case "locked" -> StatusChip.Kind.FAILED;
      default -> StatusChip.Kind.DEPLOYED;
    });
    chip.setText(getTranslation("locks.state." + lock));
    chip.getElement().setAttribute("data-lock", lock);
    return chip;
  }

  private String lockedBy(Row row) {
    if (row.lock() == null) {
      return getTranslation("error." + row.error().name());
    }
    return row.locked() && row.lock().lockedBy() != null ? row.lock().lockedBy() : getTranslation("locks.none");
  }

  private String granted(Row row) {
    if (!row.locked() || row.lock().lockedAt() == null) {
      return getTranslation("locks.none");
    }
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(getLocale())
        .withZone(ZoneId.systemDefault())
        .format(row.lock().lockedAt());
  }

  private String held(Row row) {
    if (!row.locked() || row.lock().lockedAt() == null || inspectedAt == null) {
      return getTranslation("locks.none");
    }
    Duration held = Duration.between(row.lock().lockedAt(), inspectedAt);
    if (held.isNegative()) {
      held = Duration.ZERO;
    }
    return held.toHours() > 0
        ? getTranslation("locks.held.hours", held.toHours(), held.toMinutesPart())
        : getTranslation("locks.held.minutes", held.toMinutes());
  }

  private Component action(Row row) {
    if (!row.locked()) {
      return new Span();
    }
    Button release = new Button(getTranslation("locks.release"));
    release.setId("locks-release-" + row.connection().id().value());
    release.addClassName("lbui-button--danger-outline");
    release.addClickListener(event -> onRelease.accept(row));
    return release;
  }
}
