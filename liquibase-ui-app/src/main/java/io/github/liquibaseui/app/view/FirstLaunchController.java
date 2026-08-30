package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.service.StartupStateService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.ProjectService;
import java.io.File;
import java.util.ResourceBundle;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

@Component
public class FirstLaunchController {

  private final ProjectService projectService;
  private final ProjectStateViewModel stateViewModel;
  private final StartupStateService startupStateService;
  private final ResourceBundle messages;

  @FXML
  private Button openProjectButton;
  @FXML
  private TextField driverCoordinateField;
  @FXML
  private TextField projectPathExampleField;
  @FXML
  private TextField rankOrderExampleField;
  @FXML
  private Label driverScanStateLabel;

  public FirstLaunchController(
      ProjectService projectService,
      ProjectStateViewModel stateViewModel,
      StartupStateService startupStateService,
      ResourceBundle messages
  ) {
    this.projectService = projectService;
    this.stateViewModel = stateViewModel;
    this.startupStateService = startupStateService;
    this.messages = messages;
  }

  @FXML
  public void initialize() {
    driverScanStateLabel.setVisible(false);
    driverScanStateLabel.setManaged(false);
  }

  @FXML
  public void copyDriverCoordinate() {
    copyToClipboard(driverCoordinateField.getText());
  }

  @FXML
  public void copyProjectPathExample() {
    copyToClipboard(projectPathExampleField.getText());
  }

  @FXML
  public void copyRankOrderExample() {
    copyToClipboard(rankOrderExampleField.getText());
  }

  @FXML
  public void openProjectAction() {
    Window owner = openProjectButton.getScene() == null ? null : openProjectButton.getScene().getWindow();
    Node focusOwner = openProjectButton.getScene() == null ? null : openProjectButton.getScene().getFocusOwner();
    DirectoryChooser chooser = new DirectoryChooser();
    chooser.setTitle(messages.getString("firstlaunch.openProjectDialogTitle"));
    chooser.setInitialDirectory(new File(System.getProperty("user.home")));
    File selectedDirectory = chooser.showDialog(owner);
    if (focusOwner != null) {
      Platform.runLater(focusOwner::requestFocus);
    }
    if (selectedDirectory == null) {
      return;
    }

    Project project = projectService.openOrInitialize(
        selectedDirectory.toPath(),
        selectedDirectory.getName()
    );
    stateViewModel.setProjectName(project.name());
    stateViewModel.setStatus(messages.getString("firstlaunch.projectOpenedStatus"));
    startupStateService.markProjectOpened();
  }

  @FXML
  public void rescanDriversAction() {
    startupStateService.refreshDrivers();
    String messageKey = startupStateService.hasDriversAvailable()
        ? "firstlaunch.step1.scanState.available"
        : "firstlaunch.step1.scanState.missing";
    driverScanStateLabel.setText(messages.getString(messageKey));
    driverScanStateLabel.setVisible(true);
    driverScanStateLabel.setManaged(true);
  }

  private static void copyToClipboard(String value) {
    ClipboardContent clipboardContent = new ClipboardContent();
    clipboardContent.putString(value == null ? "" : value);
    Clipboard.getSystemClipboard().setContent(clipboardContent);
  }
}
