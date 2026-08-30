package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class ConnectionsViewController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private Label selectedConnectionLabel;

  public ConnectionsViewController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = stateViewModel;
  }

  @FXML
  public void initialize() {
    selectedConnectionLabel.textProperty().bind(stateViewModel.selectedConnectionProperty());
  }
}
