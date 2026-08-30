package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class ProjectOverviewController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private Label projectLabel;

  public ProjectOverviewController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = stateViewModel;
  }

  @FXML
  public void initialize() {
    projectLabel.textProperty().bind(stateViewModel.projectNameProperty());
  }
}
