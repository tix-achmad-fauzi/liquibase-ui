package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class StatusHistoryController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private Label statusLabel;

  public StatusHistoryController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = stateViewModel;
  }

  @FXML
  public void initialize() {
    statusLabel.textProperty().bind(stateViewModel.statusProperty());
  }
}
