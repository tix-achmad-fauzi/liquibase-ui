package io.github.liquibaseui.app.view;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class SettingsVaultController {

  @FXML
  private Label vaultStateLabel;

  @FXML
  public void initialize() {
    vaultStateLabel.setText("Vault locked");
  }
}
