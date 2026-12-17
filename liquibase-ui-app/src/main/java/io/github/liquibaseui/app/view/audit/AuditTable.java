package io.github.liquibaseui.app.view.audit;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.presentation.AuditExportFormatter;
import io.github.liquibaseui.app.presentation.AuditRowView;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.StatusChip;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;

/**
 * The audit rows of mockup 9 in a panel: a mono timestamp, the operation in uppercase and colored by
 * kind, connection, user, the message, an outcome chip and a chevron. A click expands the row to its
 * {@link AuditDetailPanel}.
 */
class AuditTable extends Composite<Panel> {

  static final String TIME_COLUMN = "time";
  static final String OPERATION_COLUMN = "operation";
  static final String CONNECTION_COLUMN = "connection";
  static final String USER_COLUMN = "user";
  static final String MESSAGE_COLUMN = "message";
  static final String OUTCOME_COLUMN = "outcome";
  static final String CHEVRON_COLUMN = "chevron";
  /** Up to 500 rows plus expanded details: scroll inside the panel, not the page. */
  static final String GRID_HEIGHT = "70vh";

  private final Grid<AuditRowView> grid = new Grid<>();

  AuditTable() {
    grid.setId("audit-grid");
    grid.addClassName("lbui-table");
    grid.setHeight(GRID_HEIGHT);
    grid.addColumn(row -> localTime(row.timestamp())).setKey(TIME_COLUMN)
        .setHeader(getTranslation("audit.column.time")).setAutoWidth(true).setFlexGrow(0)
        .setPartNameGenerator(row -> "lbui-mono-cell");
    grid.addColumn(AuditRowView::operation).setKey(OPERATION_COLUMN)
        .setHeader(getTranslation("audit.column.operation")).setAutoWidth(true).setFlexGrow(0)
        .setPartNameGenerator(row -> "lbui-op-cell lbui-op-" + kind(row.operation()));
    grid.addColumn(AuditRowView::connection).setKey(CONNECTION_COLUMN)
        .setHeader(getTranslation("audit.column.connection")).setAutoWidth(true).setFlexGrow(0)
        .setPartNameGenerator(row -> "lbui-mono-cell");
    grid.addColumn(AuditRowView::actor).setKey(USER_COLUMN)
        .setHeader(getTranslation("audit.column.user")).setAutoWidth(true).setFlexGrow(0);
    grid.addColumn(AuditRowView::message).setKey(MESSAGE_COLUMN)
        .setHeader(getTranslation("audit.column.message")).setFlexGrow(1);
    grid.addColumn(new ComponentRenderer<>(this::outcomeChip)).setKey(OUTCOME_COLUMN)
        .setHeader(getTranslation("audit.column.outcome")).setWidth("9rem").setFlexGrow(0);
    grid.addColumn(new ComponentRenderer<>(this::chevron)).setKey(CHEVRON_COLUMN)
        .setHeader("").setWidth("3rem").setFlexGrow(0);
    grid.setItemDetailsRenderer(new ComponentRenderer<>(AuditDetailPanel::new));
    grid.setDetailsVisibleOnClick(false);
    grid.addItemClickListener(event -> {
      AuditRowView row = event.getItem();
      grid.setDetailsVisible(row, !grid.isDetailsVisible(row));
      grid.getDataProvider().refreshItem(row);
    });
    getContent().add(grid);
  }

  void show(List<AuditRowView> rows) {
    grid.setItems(rows);
  }

  void setGridVisible(boolean visible) {
    grid.setVisible(visible);
    getContent().setVisible(visible);
  }

  /** The kind that colors an operation: ddl, dml, rollback or lock. */
  static String kind(String operation) {
    if (operation.startsWith("ROLLBACK")) {
      return "rollback";
    }
    if (operation.startsWith("RELEASE")) {
      return "lock";
    }
    return operation.startsWith("DML") ? "dml" : "ddl";
  }

  private Component chevron(AuditRowView row) {
    Component icon = (grid.isDetailsVisible(row) ? VaadinIcon.ANGLE_DOWN : VaadinIcon.ANGLE_RIGHT).create();
    icon.getElement().setAttribute("aria-hidden", "true");
    return icon;
  }

  private Component outcomeChip(AuditRowView row) {
    StatusChip chip = new StatusChip(switch (row.outcome()) {
      case AuditExportFormatter.OUTCOME_SUCCESS -> StatusChip.Kind.DEPLOYED;
      case AuditExportFormatter.OUTCOME_FAILED -> StatusChip.Kind.FAILED;
      default -> StatusChip.Kind.PENDING;
    });
    chip.setText(getTranslation("audit.outcome." + row.outcome()));
    chip.getElement().setAttribute("data-outcome", row.outcome());
    return chip;
  }

  private String localTime(String isoTimestamp) {
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(getLocale())
        .withZone(ZoneId.systemDefault())
        .format(OffsetDateTime.parse(isoTimestamp));
  }

  Grid<AuditRowView> grid() {
    return grid;
  }
}
