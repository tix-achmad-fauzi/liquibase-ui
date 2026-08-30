package io.github.liquibaseui.app.navigation;

import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public class PageHeader extends HBox {

  private final Label titleLabel = new Label();
  private final Label subtitleLabel = new Label();
  private final Label selectorLabel = new Label("Logical database");
  private final ComboBox<String> logicalDatabaseSelector = new ComboBox<>();

  public PageHeader() {
    getStyleClass().add("page-header");
    setSpacing(16);
    setAlignment(Pos.CENTER_LEFT);

    titleLabel.getStyleClass().add("page-title");
    subtitleLabel.getStyleClass().add("page-subtitle");
    VBox textColumn = new VBox(4, titleLabel, subtitleLabel);

    selectorLabel.getStyleClass().add("logical-db-label");
    logicalDatabaseSelector.getStyleClass().add("logical-db-selector");
    logicalDatabaseSelector.setPromptText("Select logical database");
    logicalDatabaseSelector.setAccessibleText("Logical database selector");
    VBox selectorColumn = new VBox(4, selectorLabel, logicalDatabaseSelector);
    selectorColumn.setAlignment(Pos.CENTER_RIGHT);

    HBox spacer = new HBox();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    getChildren().setAll(textColumn, spacer, selectorColumn);
  }

  public void setTitle(String value) {
    titleLabel.setText(value);
  }

  public void setSubtitle(String value) {
    subtitleLabel.setText(value);
  }

  public ComboBox<String> logicalDatabaseSelector() {
    return logicalDatabaseSelector;
  }

  public void setProjectOpen(boolean projectOpen) {
    logicalDatabaseSelector.setDisable(!projectOpen);
    if (!projectOpen) {
      logicalDatabaseSelector.getSelectionModel().clearSelection();
      logicalDatabaseSelector.setPromptText("No logical database selected");
      return;
    }
    logicalDatabaseSelector.setPromptText("Select logical database");
  }

  public void setLogicalDatabaseLabel(String value) {
    selectorLabel.setText(value);
  }
}
