package io.github.liquibaseui.app.view.overview;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.presentation.MatrixCellView;
import io.github.liquibaseui.app.presentation.MatrixRowView;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * The changeset × environment matrix (mockup 1): one row per DDL changeset in changelog order, a
 * rollback column, and one {@link StatusChip} column per environment in rank order. The environment
 * columns are rebuilt for each model, because the environments belong to the project. Clicking a
 * cell reports the row and environment, for the cell detail. A legend lists every chip.
 */
class MatrixGrid extends Composite<Panel> {

  static final String ENVIRONMENT_COLUMN_PREFIX = "env:";

  private final Grid<MatrixRowView> grid = new Grid<>();
  private OverviewModel model;

  MatrixGrid(Runnable onRefresh, BiConsumer<MatrixRowView, String> onCellSelected) {
    Panel panel = getContent();
    panel.setId("overview-matrix");
    panel.setTitle(getTranslation("overview.matrix.title"));
    Button refresh = new Button(getTranslation("overview.refresh"), event -> onRefresh.run());
    refresh.setId("overview-refresh");
    panel.setActions(refresh);
    grid.setId("matrix-grid");
    grid.addClassName("lbui-table");
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("overview.matrix.empty"));
    grid.addItemClickListener(event -> {
      String key = event.getColumn() == null ? null : event.getColumn().getKey();
      if (key != null && key.startsWith(ENVIRONMENT_COLUMN_PREFIX)) {
        onCellSelected.accept(event.getItem(), key.substring(ENVIRONMENT_COLUMN_PREFIX.length()));
      }
    });
    panel.add(grid, legend());
  }

  void show(OverviewModel overview) {
    this.model = overview;
    getContent().setSubtitle(getTranslation("overview.matrix.subtitle",
        overview.logicalDatabase().changelogs().ddlRoot().toString().replace('\\', '/')));
    grid.removeAllColumns();
    grid.addColumn(new ComponentRenderer<>(this::changesetCell)).setKey("changeset")
        .setHeader(getTranslation("overview.matrix.changeset")).setFlexGrow(3);
    grid.addColumn(row -> changeset(row)
            .map(value -> getTranslation(value.rollbackAvailable()
                ? "overview.matrix.rollback.defined"
                : "overview.matrix.rollback.none"))
            .orElse(""))
        .setKey("rollback").setHeader(getTranslation("overview.matrix.rollback")).setAutoWidth(true).setFlexGrow(0)
        .setPartNameGenerator(row -> changeset(row).map(value -> value.rollbackAvailable()
            ? "lbui-rollback-defined" : "lbui-rollback-none").orElse(""));
    for (EnvironmentStatus status : overview.environments()) {
      String name = status.environment().name();
      grid.addColumn(new ComponentRenderer<>(row -> new StatusChip(StatusChip.Kind.fromState(
              row.cell(name).map(MatrixCellView::state).orElse(null)))))
          .setKey(ENVIRONMENT_COLUMN_PREFIX + name)
          .setHeader(name)
          .setAutoWidth(true);
    }
    grid.setItems(overview.rows());
  }

  Grid<MatrixRowView> grid() {
    return grid;
  }

  private Div changesetCell(MatrixRowView row) {
    Optional<NormalizedChangeset> changeset = changeset(row);
    Span id = new Span(changeset.map(value -> value.key().id()).orElse(row.changesetKeyDisplay()));
    id.addClassName("lbui-mono");
    Span origin = new Span(changeset.map(value -> getTranslation("overview.matrix.origin",
        value.key().path().toString().replace('\\', '/'), value.key().author())).orElse(""));
    origin.addClassName("lbui-text-tertiary");
    Div cell = new Div(id, origin);
    cell.addClassName("lbui-changeset-cell");
    return cell;
  }

  private Optional<NormalizedChangeset> changeset(MatrixRowView row) {
    return model == null ? Optional.empty() : model.changeset(row);
  }

  private HorizontalLayout legend() {
    Span caption = new Span(getTranslation("overview.legend"));
    caption.addClassName("lbui-text-tertiary");
    HorizontalLayout legend = new HorizontalLayout(caption);
    legend.setId("overview-legend");
    legend.addClassName("lbui-legend");
    legend.setSpacing(false);
    for (StatusChip.Kind kind : StatusChip.Kind.values()) {
      legend.add(new StatusChip(kind));
    }
    return legend;
  }
}
