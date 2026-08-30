package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import java.util.List;
import java.util.Objects;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import org.springframework.stereotype.Component;

@Component
public class EnvironmentManagementController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private ListView<String> environmentListView;
  @FXML
  private Label reorderWarningLabel;
  @FXML
  private CheckBox protectedEnvironmentCheckBox;

  public EnvironmentManagementController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    environmentListView.setItems(FXCollections.observableArrayList("dev (rank 1)"));
    reorderWarningLabel.setVisible(false);
    reorderWarningLabel.setManaged(false);
    protectedEnvironmentCheckBox.selectedProperty().bindBidirectional(stateViewModel.protectedEnvironmentProperty());
  }

  public void setEnvironmentRows(List<String> rows) {
    environmentListView.setItems(FXCollections.observableArrayList(rows));
  }

  public void showReorderWarning(boolean visible, String message) {
    reorderWarningLabel.setVisible(visible);
    reorderWarningLabel.setManaged(visible);
    reorderWarningLabel.setText(message);
  }
}
