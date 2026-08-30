package io.github.liquibaseui.app.view;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class FirstLaunchController {

  @FXML
  private Label firstLaunchMessageLabel;
  @FXML
  private Label firstLaunchNextStepLabel;

  @FXML
  public void initialize() {
    firstLaunchMessageLabel.setText("Initial setup flow arrives in v4.");
    firstLaunchNextStepLabel.setText("Use Connections and Drivers to prepare environments in this release.");
  }
}
