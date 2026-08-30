package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class StartViewController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private Label projectNameLabel;

  public StartViewController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = stateViewModel;
  }

  @FXML
  public void initialize() {
    projectNameLabel.textProperty().bind(stateViewModel.projectNameProperty());
  }
}
