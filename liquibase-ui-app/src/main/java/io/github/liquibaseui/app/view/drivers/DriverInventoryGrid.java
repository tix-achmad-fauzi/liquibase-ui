package io.github.liquibaseui.app.view.drivers;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.function.ValueProvider;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.StatusChip;
import java.util.List;
import java.util.Optional;

/**
 * Read-only table of the scanned driver and extension JARs (mockup 8) in a panel: artifact (mono),
 * type, version, detected driver class (mono), class loader, coordinates, SHA-256, status chip and
 * warning. Every column header and value label is translated.
 */
class DriverInventoryGrid extends Composite<Panel> {

  private final Grid<DriverRow> grid = new Grid<>();

  static final int SHA256_PREFIX_LENGTH = 16;
  /** Fits the longest chip label ("Loaded with warning"); auto width misreads a full-width chip. */
  static final String STATUS_COLUMN_WIDTH = "11.5rem";

  DriverInventoryGrid() {
    grid.setId("driver-inventory-grid");
    grid.addClassName("lbui-table");
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("drivers.grid.empty"));

    mono(textColumn("artifact", DriverRow::fileName));
    textColumn("kind", row -> getTranslation(row.kind().labelKey()));
    textColumn("version", row -> orDash(row.version()));
    mono(textColumn("detectedClass", row -> orDash(row.detectedClass())));
    textColumn("classloader", row -> getTranslation(row.status() == DriverRow.Status.INVALID
        ? "drivers.grid.notAvailable" : "drivers.classloader.isolated"));
    mono(textColumn("coordinates", DriverRow::coordinates));
    mono(textColumn("sha256", DriverInventoryGrid::shortSha256).setTooltipGenerator(DriverRow::sha256));
    grid.addColumn(new ComponentRenderer<>(this::statusChip))
        .setKey("status")
        .setHeader(getTranslation("drivers.grid.status"))
        .setWidth(STATUS_COLUMN_WIDTH)
        .setFlexGrow(0)
        .setTextAlign(ColumnTextAlign.START);
    textColumn("warning", row -> row.warningKey().map(this::getTranslation).orElse(""));
    getContent().add(grid);
  }

  void show(List<DriverRow> rows) {
    grid.setItems(rows);
  }

  Grid<DriverRow> grid() {
    return grid;
  }

  private static Grid.Column<DriverRow> mono(Grid.Column<DriverRow> column) {
    return column.setPartNameGenerator(row -> "lbui-mono-cell");
  }

  private Grid.Column<DriverRow> textColumn(String key, ValueProvider<DriverRow, String> value) {
    return grid.addColumn(value)
        .setKey(key)
        .setHeader(getTranslation("drivers.grid." + key))
        .setAutoWidth(true)
        .setResizable(true)
        .setSortable(false);
  }

  private StatusChip statusChip(DriverRow row) {
    StatusChip chip = new StatusChip(switch (row.status()) {
      case LOADED -> StatusChip.Kind.DEPLOYED;
      case WARNING -> StatusChip.Kind.CHECKSUM_DRIFT;
      case INVALID -> StatusChip.Kind.FAILED;
    });
    chip.setText(getTranslation(row.status().labelKey()));
    return chip;
  }

  private String orDash(Optional<String> value) {
    return value.orElseGet(() -> getTranslation("drivers.grid.notAvailable"));
  }

  static String shortSha256(DriverRow row) {
    String sha256 = row.sha256();
    return sha256.length() <= SHA256_PREFIX_LENGTH ? sha256 : sha256.substring(0, SHA256_PREFIX_LENGTH) + "…";
  }
}
