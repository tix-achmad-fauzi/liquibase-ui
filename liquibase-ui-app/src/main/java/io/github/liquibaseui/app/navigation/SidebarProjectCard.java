package io.github.liquibaseui.app.navigation;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import java.util.ResourceBundle;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public class SidebarProjectCard extends VBox {

  private final Label projectNameLabel = new Label();
  private final Label projectPathLabel = new Label();
  private final Label branchBadgeLabel = new Label("Branch");
  private final Label uncommittedBadgeLabel = new Label("Clean");

  public SidebarProjectCard(
      ProjectStateViewModel stateViewModel,
      ReadOnlyStringProperty branchProperty,
      ReadOnlyBooleanProperty projectOpenProperty,
      ResourceBundle messages
  ) {
    getStyleClass().add("sidebar-project-card");
    setSpacing(8);

    Label sectionLabel = new Label(messages.getString("shell.projectCardTitle"));
    sectionLabel.getStyleClass().add("sidebar-project-card-title");

    projectNameLabel.getStyleClass().add("sidebar-project-name");
    projectPathLabel.getStyleClass().add("sidebar-project-path");
    projectPathLabel.setText(System.getProperty("user.dir", ""));

    branchBadgeLabel.getStyleClass().addAll("sidebar-badge", "sidebar-badge-branch");
    if (branchProperty != null) {
      branchBadgeLabel.textProperty().bind(branchProperty);
    }
    uncommittedBadgeLabel.getStyleClass().addAll("sidebar-badge", "sidebar-badge-clean");

    projectNameLabel.textProperty().bind(Bindings.when(projectOpenProperty)
        .then(stateViewModel.projectNameProperty())
        .otherwise(messages.getString("shell.noProjectOpen")));
    projectPathLabel.textProperty().bind(Bindings.when(projectOpenProperty)
        .then(System.getProperty("user.dir", ""))
        .otherwise(messages.getString("shell.projectPathPlaceholder")));
    branchBadgeLabel.visibleProperty().bind(projectOpenProperty);
    branchBadgeLabel.managedProperty().bind(branchBadgeLabel.visibleProperty());
    uncommittedBadgeLabel.visibleProperty().bind(projectOpenProperty);
    uncommittedBadgeLabel.managedProperty().bind(uncommittedBadgeLabel.visibleProperty());

    HBox badges = new HBox(6, branchBadgeLabel, uncommittedBadgeLabel);
    badges.setAlignment(Pos.CENTER_LEFT);
    getChildren().setAll(sectionLabel, projectNameLabel, projectPathLabel, badges);
  }
}
