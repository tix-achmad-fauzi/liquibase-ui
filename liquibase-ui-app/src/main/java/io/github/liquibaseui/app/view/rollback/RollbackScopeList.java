package io.github.liquibaseui.app.view.rollback;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.presentation.RollbackRowView;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.view.rollback.RollbackScopeLoader.Row;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidate;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidateSql;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "Applied changesets, newest first" (mockup 5): every applied DDL changeset with an In scope,
 * Blocked or Untouched badge. A scoped changeset without a defined or supported rollback says so
 * explicitly; such a row blocks the rollback. Rows are rendered by {@link RollbackScopeRow}; the
 * per-changeset SQL (docs/v9) is filled in with {@link #showSql} once it has loaded.
 */
class RollbackScopeList extends Composite<Panel> {

  static final String ROW_COLUMN = "changeset";

  private final Grid<Row> grid = new Grid<>();
  private List<RollbackRowView> scopeRows = List.of();
  private Map<String, RollbackCandidateSql> sql = Map.of();
  private boolean sqlLoading;

  RollbackScopeList() {
    Panel card = getContent();
    card.setId("rollback-scope");
    Span order = new Span(getTranslation("rollback.scope.order"));
    order.addClassName("lbui-text-tertiary");
    card.setActions(order);
    grid.setId("rollback-grid");
    grid.addClassNames("lbui-table", "lbui-table--headless");
    grid.setAriaLabel(getTranslation("rollback.scope.changeset"));
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("rollback.scope.empty"));
    grid.addColumn(new ComponentRenderer<>(this::row)).setKey(ROW_COLUMN)
        .setHeader(getTranslation("rollback.scope.changeset"));
    card.add(grid);
    show(List.of());
  }

  void show(List<Row> rows) {
    List<RollbackRowView> scoped = new ArrayList<>();
    for (Row row : rows) {
      if (row.inScope()) {
        scoped.add(scopeRow(scoped.size() + 1, row));
      }
    }
    scopeRows = List.copyOf(scoped);
    sql = Map.of();
    sqlLoading = rows.stream().anyMatch(RollbackScopeRow::eligible);
    getContent().setTitle(getTranslation("rollback.scope.title", scopeRows.size(), rows.size()));
    grid.setItems(rows);
  }

  /** The scoped rows in rollback order, as the execution gate judges them. */
  List<RollbackRowView> scopeRows() {
    return scopeRows;
  }

  /**
   * Fills in the per-changeset SQL that arrived after the rows were shown; rows are rendered again,
   * so each eligible row swaps its loading text for its SQL or its own error.
   */
  void showSql(Map<String, RollbackCandidateSql> sqlByIdentifier) {
    sql = Map.copyOf(sqlByIdentifier);
    sqlLoading = false;
    grid.getDataProvider().refreshAll();
  }

  /** The SQL could not be read at all (the failure is already notified): rows stop saying "loading". */
  void sqlFailed() {
    sqlLoading = false;
    grid.getDataProvider().refreshAll();
  }

  private RollbackRowView scopeRow(int order, Row row) {
    RollbackCandidate candidate = row.candidate();
    return new RollbackRowView(order, RollbackScopeLoader.identifier(row.key()), "",
        candidate.rollbackDefined(), candidate.rollbackSupported(), new RollbackScopeRow(row, false, null).warning());
  }

  private RollbackScopeRow row(Row row) {
    return new RollbackScopeRow(row, sqlLoading, sql.get(RollbackScopeLoader.identifier(row.key())));
  }
}
