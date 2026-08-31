package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.service.ThemeService;
import io.github.liquibaseui.app.service.ThemeService.Theme;
import java.text.MessageFormat;
import java.util.Objects;
import java.util.ResourceBundle;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class SettingsVaultController {

  private final ThemeService themeService;

  @FXML
  private Label vaultStateLabel;
  @FXML
  private CheckBox darkThemeToggle;
  @FXML
  private Label activeThemeLabel;
  @FXML
  private ResourceBundle resources;

  public SettingsVaultController(ThemeService themeService) {
    this.themeService = Objects.requireNonNull(themeService, "themeService is required");
  }

  @FXML
  public void initialize() {
    vaultStateLabel.setText("Vault locked");
    Theme activeTheme = themeService.activeTheme();
    darkThemeToggle.setSelected(activeTheme == Theme.DARK);
    updateActiveThemeLabel(activeTheme);
  }

  @FXML
  public void toggleThemeAction() {
    Theme selectedTheme = darkThemeToggle.isSelected() ? Theme.DARK : Theme.LIGHT;
    if (darkThemeToggle.getScene() != null) {
      themeService.applyTheme(darkThemeToggle.getScene(), selectedTheme);
    }
    updateActiveThemeLabel(selectedTheme);
  }

  private void updateActiveThemeLabel(Theme theme) {
    String selectedLabel = theme == Theme.DARK
        ? resources.getString("settings.theme.dark")
        : resources.getString("settings.theme.light");
    activeThemeLabel.setText(MessageFormat.format(
        resources.getString("settings.theme.active"),
        selectedLabel
    ));
  }
}
