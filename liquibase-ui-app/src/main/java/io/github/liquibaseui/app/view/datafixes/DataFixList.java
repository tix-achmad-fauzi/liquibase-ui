package io.github.liquibaseui.app.view.datafixes;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.app.view.datafixes.DataFixLoader.Row;
import io.github.liquibaseui.app.view.datafixes.DataFixLoader.State;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * "dml/ — free-running changesets" (mockup 4): one row per DML changeset in changelog order, with a
 * checkbox for pending fixes and a state badge (Idle, Selected, Applied, Failed). Selection follows
 * {@link DataFixSelection}: always the next pending fixes.
 */
class DataFixList extends Composite<Panel> {

  static final String ROW_COLUMN = "datafix";

  private final Grid<Row> grid = new Grid<>();
  private final Runnable onSelectionChanged;
  private DataFixSelection selection = DataFixSelection.empty();

  DataFixList(Runnable onSelectionChanged) {
    this.onSelectionChanged = onSelectionChanged;
    Panel card = getContent();
    card.setId("datafixes-list");
    grid.setId("datafixes-grid");
    grid.addClassName("lbui-table");
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("datafixes.empty"));
    grid.addColumn(new ComponentRenderer<>(this::row)).setKey(ROW_COLUMN)
        .setHeader(getTranslation("datafixes.changeset"));
    card.add(grid);
  }

  void show(Path dmlChangelog, List<Row> rows) {
    getContent().setTitle(getTranslation("datafixes.list.title", folder(dmlChangelog)));
    selection = new DataFixSelection(rows);
    grid.setItems(rows);
  }

  DataFixSelection selection() {
    return selection;
  }

  private Div row(Row row) {
    Checkbox select = new Checkbox(selection.isSelected(row));
    select.setEnabled(row.pending());
    select.setAriaLabel(getTranslation("datafixes.select", row.changeset().key().id()));
    select.addValueChangeListener(event -> {
      if (event.isFromClient()) {
        selection.set(row, event.getValue());
        grid.getDataProvider().refreshAll();
        onSelectionChanged.run();
      }
    });
    Span id = new Span(row.changeset().key().id());
    id.addClassName("lbui-mono");
    HorizontalLayout heading = new HorizontalLayout(select, id);
    heading.setPadding(false);
    heading.setWidthFull();
    heading.setAlignItems(FlexComponent.Alignment.BASELINE);
    heading.addToEnd(chip(row));
    Span meta = new Span(getTranslation("datafixes.meta", slashed(row.changeset().key().path()),
        row.changeset().key().author(), contexts(row)));
    meta.addClassName("lbui-text-tertiary");
    Div container = new Div(heading, new Div(meta));
    container.addClassName("lbui-changeset-cell");
    container.getElement().setAttribute("data-state", rowState(row));
    return container;
  }

  /** The row states reuse the changeset-state chip looks; the label stays the data fix's own. */
  private StatusChip chip(Row row) {
    String state = rowState(row);
    StatusChip chip = new StatusChip(switch (state) {
      case "applied" -> StatusChip.Kind.DEPLOYED;
      case "failed" -> StatusChip.Kind.FAILED;
      case "selected" -> StatusChip.Kind.PENDING;
      default -> StatusChip.Kind.NOT_DEPLOYED;
    });
    chip.setText(getTranslation("datafixes.state." + state));
    return chip;
  }

  private String rowState(Row row) {
    if (row.state() == State.APPLIED) {
      return "applied";
    }
    if (row.state() == State.FAILED) {
      return "failed";
    }
    return selection.isSelected(row) ? "selected" : "idle";
  }

  /** Context names; the engine passes Liquibase's expression text ({@code "()"} for none). */
  private String contexts(Row row) {
    Set<String> names = new TreeSet<>();
    for (String expression : row.changeset().contexts()) {
      for (String part : expression.split(",")) {
        String name = part.replace("(", "").replace(")", "").trim();
        if (!name.isEmpty()) {
          names.add(name);
        }
      }
    }
    return names.isEmpty() ? getTranslation("datafixes.contexts.any") : String.join(", ", names);
  }

  private static String folder(Path changelog) {
    Path parent = changelog.getParent();
    return parent == null ? slashed(changelog) : slashed(parent) + "/";
  }

  private static String slashed(Path path) {
    return path.toString().replace('\\', '/');
  }
}
