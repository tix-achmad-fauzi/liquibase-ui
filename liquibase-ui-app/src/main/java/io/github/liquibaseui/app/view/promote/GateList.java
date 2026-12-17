package io.github.liquibaseui.app.view.promote;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.app.view.promote.GateRows.GateRow;
import io.github.liquibaseui.app.view.promote.GateRows.Kind;
import java.util.ArrayList;
import java.util.List;

/**
 * "Gate evaluation, in changelog order" (mockup 3): one row per DDL changeset with its two-digit
 * order, mono id, a state chip and the evidence line. A drifted row offers "View diff"; the boundary
 * row of an overridable gate offers "Override…", which opens the same dialog as the summary panel.
 */
class GateList extends Composite<Panel> {

  static final String ROW_COLUMN = "gate";

  private final Grid<GateRow> grid = new Grid<>();
  private final Runnable onOverride;
  private boolean overridable;

  GateList(Runnable onOverride) {
    this.onOverride = onOverride;
    Panel panel = getContent();
    panel.setId("promote-gate");
    panel.setTitle(getTranslation("promote.gate.title"));
    grid.setId("promote-gate-grid");
    grid.addClassName("lbui-table");
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("promote.gate.empty"));
    grid.addColumn(new ComponentRenderer<>(this::row)).setKey(ROW_COLUMN)
        .setHeader(getTranslation("promote.gate.changeset"));
    panel.add(grid);
  }

  /** {@code overridable}: a gap or checksum drift on the predecessor that a reasoned override can open. */
  void show(List<GateRow> rows, boolean overridable) {
    this.overridable = overridable;
    grid.setItems(rows);
  }

  private Div row(GateRow row) {
    Span order = new Span(String.format("%02d", row.order()));
    order.addClassNames("lbui-mono", "lbui-text-tertiary");
    Span id = new Span(row.changeset().key().id());
    id.addClassName("lbui-mono");
    HorizontalLayout heading = new HorizontalLayout(order, id);
    heading.setPadding(false);
    heading.setAlignItems(HorizontalLayout.Alignment.CENTER);
    heading.setWidthFull();
    HorizontalLayout trailing = new HorizontalLayout(chip(row.kind()));
    trailing.setPadding(false);
    trailing.setAlignItems(HorizontalLayout.Alignment.CENTER);
    actions(row).forEach(trailing::add);
    heading.addToEnd(trailing);
    Span evidence = new Span(getTranslation(row.evidenceKey(), row.evidenceArgs().toArray()));
    evidence.addClassName("lbui-text-tertiary");
    Div line = new Div(evidence);
    line.getElement().setAttribute("data-evidence", "");
    Div container = new Div(heading, line);
    container.addClassName("lbui-changeset-cell");
    container.getElement().setAttribute("data-kind", row.kind().name());
    return container;
  }

  private List<Button> actions(GateRow row) {
    boolean drifted = row.kind() == Kind.CHECKSUM_DRIFT || row.kind() == Kind.TARGET_DRIFT;
    boolean boundary = overridable && (row.kind() == Kind.CHECKSUM_DRIFT || row.kind() == Kind.NOT_IN_PREDECESSOR);
    List<Button> buttons = new ArrayList<>();
    if (drifted && row.evidenceArgs().size() >= 2) {
      Button diff = new Button(getTranslation("promote.gate.viewDiff"),
          event -> new DiffDialog(row.changeset().key().id(), row.evidenceArgs().get(1), row.evidenceArgs().get(0)).open());
      diff.addThemeVariants(ButtonVariant.AURA_TERTIARY);
      diff.addClassName("lbui-gate-diff");
      buttons.add(diff);
    }
    if (boundary) {
      Button override = new Button(getTranslation("promote.gate.override"), event -> onOverride.run());
      override.addClassNames("lbui-button--danger-outline", "lbui-gate-override");
      buttons.add(override);
    }
    return buttons;
  }

  /** The gate kinds reuse the changeset-state chip looks (design meta table); the label stays the gate's. */
  private StatusChip chip(Kind kind) {
    StatusChip chip = new StatusChip(switch (kind) {
      case ALREADY_THERE -> StatusChip.Kind.DEPLOYED;
      case PROMOTABLE -> StatusChip.Kind.PENDING;
      case NOT_IN_PREDECESSOR, CHECKSUM_DRIFT -> StatusChip.Kind.CHECKSUM_DRIFT;
      case TARGET_DRIFT -> StatusChip.Kind.FAILED;
      case BLOCKED -> StatusChip.Kind.BLOCKED_BY_GATE;
    });
    chip.setText(getTranslation("promote.kind." + kind.name()));
    return chip;
  }
}
