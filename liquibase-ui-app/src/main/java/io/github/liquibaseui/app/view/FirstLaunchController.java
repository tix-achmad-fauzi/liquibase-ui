package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.service.StartupStateService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.service.ProjectService;
import java.io.File;
import java.text.MessageFormat;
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
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.springframework.stereotype.Component;

@Component
public class FirstLaunchController {

  private final ProjectService projectService;
  private final ProjectRepository projectRepository;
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
  @FXML
  private Button importPropertiesButton;

  public FirstLaunchController(
      ProjectService projectService,
      ProjectRepository projectRepository,
      ProjectStateViewModel stateViewModel,
      StartupStateService startupStateService,
      ResourceBundle messages
  ) {
    this.projectService = projectService;
    this.projectRepository = projectRepository;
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

  @FXML
  public void importLiquibasePropertiesAction() {
    Window owner = importPropertiesButton.getScene() == null ? null : importPropertiesButton.getScene().getWindow();
    FileChooser chooser = new FileChooser();
    chooser.setTitle(messages.getString("firstlaunch.importDialogTitle"));
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Properties", "*.properties"));
    File selected = chooser.showOpenDialog(owner);
    if (selected == null) {
      return;
    }

    ProjectRepository.ImportResult result = projectRepository.importLiquibaseProperties(
        selected.toPath().getParent(),
        selected.toPath()
    );
    applyImportedProject(result);
  }

  void applyImportedProject(ProjectRepository.ImportResult result) {
    stateViewModel.setProjectName(result.project().name());
    stateViewModel.setStatus(MessageFormat.format(
        messages.getString("firstlaunch.importSuccess"),
        result.unsupportedKeys().size(),
        result.skippedSecretKeys().size()
    ));
    startupStateService.markProjectOpened();
  }

  private static void copyToClipboard(String value) {
    ClipboardContent clipboardContent = new ClipboardContent();
    clipboardContent.putString(value == null ? "" : value);
    Clipboard.getSystemClipboard().setContent(clipboardContent);
  }
}
