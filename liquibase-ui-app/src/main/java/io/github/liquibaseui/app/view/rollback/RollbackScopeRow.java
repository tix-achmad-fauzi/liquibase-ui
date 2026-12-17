package io.github.liquibaseui.app.view.rollback;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import io.github.liquibaseui.app.ui.CodeBlock;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.app.view.rollback.RollbackScopeLoader.Row;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidate;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidateSql;
import java.util.Objects;

/**
 * One applied changeset on the Rollback screen (mockup 5): id, state badge, file and author, the
 * explicit warning for a scoped row without a defined or supported rollback and, under a row whose
 * rollback is defined and supported, the SQL that rolling that changeset back runs (docs/v9).
 *
 * <p>The SQL is already redacted by the engine adapter; this class only displays it. A row that is
 * out of scope, or in scope without a supported rollback, never shows SQL. While the SQL is still
 * loading the row says so; if the SQL of this row failed, the row shows its {@code error.<CODE>}
 * message and nothing else is affected.
 */
class RollbackScopeRow extends Composite<Div> {

  private final Row row;

  /**
   * @param sqlLoading the per-changeset SQL has not arrived yet
   * @param sql        the SQL result of this changeset, or {@code null} when none is known
   */
  RollbackScopeRow(Row row, boolean sqlLoading, RollbackCandidateSql sql) {
    this.row = Objects.requireNonNull(row, "row is required");
    Div container = getContent();
    container.addClassName("lbui-changeset-cell");
    container.getElement().setAttribute("data-state", state());
    Span id = new Span(row.key().id());
    id.addClassName("lbui-mono");
    HorizontalLayout heading = new HorizontalLayout(id);
    heading.setPadding(false);
    heading.setWidthFull();
    heading.setAlignItems(FlexComponent.Alignment.BASELINE);
    heading.addToEnd(chip());
    Span meta = new Span(getTranslation("rollback.scope.meta", slashed(), row.key().author()));
    meta.addClassName("lbui-text-tertiary");
    container.add(heading, new Div(meta));
    String warning = warning();
    if (!warning.isEmpty()) {
      Span text = new Span(warning);
      text.getElement().setAttribute("data-warning", "true");
      text.addClassName("lbui-rollback-warning");
      container.add(new Div(text));
    }
    if (eligible(row)) {
      addSql(container, sqlLoading, sql);
    }
  }

  /** A scoped changeset whose rollback is defined and supported: the only kind that shows SQL. */
  static boolean eligible(Row row) {
    if (!row.inScope()) {
      return false;
    }
    RollbackCandidate candidate = row.candidate();
    return candidate.rollbackDefined() && candidate.rollbackSupported();
  }

  /** The text of the "blocked" warning, or empty when the row has none. */
  String warning() {
    if (!row.inScope()) {
      return "";
    }
    if (!row.candidate().rollbackDefined()) {
      return getTranslation("rollback.warning.undefined", slashed());
    }
    return row.candidate().rollbackSupported() ? "" : getTranslation("rollback.warning.unsupported");
  }

  private void addSql(Div container, boolean sqlLoading, RollbackCandidateSql sql) {
    if (sql != null && sql.sql().isPresent()) {
      CodeBlock block = new CodeBlock(sql.sql().get()).withCopyButton(getTranslation("rollback.sql.copy"));
      block.getElement().setAttribute("data-rollback-sql", "true");
      container.add(block);
    } else if (sql != null && sql.error().isPresent()) {
      Span error = new Span(getTranslation("error." + sql.error().get().name()));
      error.getElement().setAttribute("data-sql-error", sql.error().get().name());
      error.addClassName("lbui-rollback-warning");
      container.add(new Div(error));
    } else if (sqlLoading) {
      Span loading = new Span(getTranslation("rollback.sql.loading"));
      loading.getElement().setAttribute("data-sql-loading", "true");
      loading.addClassName("lbui-text-tertiary");
      container.add(new Div(loading));
    }
  }

  /** The row states reuse the changeset-state chip looks; the label stays the rollback state's own. */
  private StatusChip chip() {
    String state = state();
    StatusChip chip = new StatusChip(switch (state) {
      case "in-scope" -> StatusChip.Kind.PENDING;
      case "blocked" -> StatusChip.Kind.FAILED;
      default -> StatusChip.Kind.NOT_DEPLOYED;
    });
    chip.setText(getTranslation("rollback.state." + state));
    return chip;
  }

  private String state() {
    if (!row.inScope()) {
      return "untouched";
    }
    return eligible(row) ? "in-scope" : "blocked";
  }

  private String slashed() {
    return row.key().path().toString().replace('\\', '/');
  }
}
