package io.github.liquibaseui.app.view.drift;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Paragraph;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.view.drift.DriftRows.Row;
import io.github.liquibaseui.core.port.DriftDetectionPort.DriftReport;
import java.util.List;

/**
 * The result of one drift check: an outcome chip in the panel header, a one-line summary and, when
 * something differs, the report table. It shows nothing until {@link #show} gets a report.
 */
final class DriftReportPanel extends Composite<Panel> {

  private final Badge outcome = new Badge();
  private final Paragraph summary = new Paragraph();
  private final Grid<Row> report = new Grid<>();
  private String targetName;
  private String baselineName;

  DriftReportPanel() {
    Panel panel = getContent();
    panel.setTitle(getTranslation("drift.report.title"));
    outcome.setId("drift-outcome");
    outcome.addClassName("lbui-chip");
    summary.setId("drift-summary");
    buildReport();
    panel.setActions(outcome);
    panel.add(summary, report);
    show(null, null, null);
  }

  /** Shows {@code result} for the checked and baseline environment names, or clears the panel. */
  void show(DriftReport result, String checkedTargetName, String checkedBaselineName) {
    targetName = checkedTargetName;
    baselineName = checkedBaselineName;
    boolean present = result != null;
    setVisible(present);
    outcome.setVisible(present);
    summary.setVisible(present);
    report.setVisible(present && !result.items().isEmpty());
    if (!present) {
      report.setItems(List.of());
      return;
    }
    boolean drift = result.driftDetected();
    outcome.setText(getTranslation(drift ? "drift.outcome.drift" : "drift.outcome.none"));
    outcome.removeThemeVariants(BadgeVariant.WARNING, BadgeVariant.SUCCESS);
    outcome.addThemeVariants(drift ? BadgeVariant.WARNING : BadgeVariant.SUCCESS);
    outcome.getElement().setAttribute("data-outcome", drift ? "drift" : "none");
    outcome.getElement().setAttribute("data-state", drift ? "CHECKSUM_DRIFT" : "DEPLOYED");
    int count = result.items().size();
    summary.setText(!drift ? getTranslation("drift.summary.none", targetName, baselineName)
        : count == 1 ? getTranslation("drift.summary.one", targetName, baselineName)
        : getTranslation("drift.summary.many", targetName, baselineName, count));
    report.setItems(DriftRows.of(result.items()));
  }

  private void buildReport() {
    report.setId("drift-report");
    report.addClassName("lbui-table");
    report.addThemeVariants(GridVariant.AURA_NO_BORDER);
    report.setAllRowsVisible(true);
    report.addColumn(row -> getTranslation("drift.kind." + row.kind().name())).setKey(DriftView.KIND_COLUMN)
        .setHeader(getTranslation("drift.column.change")).setAutoWidth(true).setFlexGrow(0);
    report.addColumn(row -> row.typeKey() == null ? row.rawType() : getTranslation(row.typeKey()))
        .setKey(DriftView.TYPE_COLUMN)
        .setHeader(getTranslation("drift.column.type")).setAutoWidth(true).setFlexGrow(0);
    report.addColumn(Row::objectName).setKey(DriftView.OBJECT_COLUMN)
        .setHeader(getTranslation("drift.column.object")).setAutoWidth(true);
    report.addColumn(this::detail).setKey(DriftView.DETAIL_COLUMN)
        .setHeader(getTranslation("drift.column.detail")).setFlexGrow(1);
  }

  private String detail(Row row) {
    return switch (row.kind()) {
      case MISSING, UNEXPECTED -> getTranslation("drift.detail." + row.kind().name(), baselineName, targetName);
      case CHANGED, OTHER -> row.detail();
    };
  }
}
