package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.service.ChangesetAuthoringService;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.AuthoringFormat;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.AuthoringRequest;
import java.nio.file.Path;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.springframework.stereotype.Component;

@Component
public class ChangesetAuthoringController {

  private final ChangesetAuthoringService changesetAuthoringService;
  private int stepIndex;

  @FXML
  private VBox metadataStepPane;
  @FXML
  private VBox sqlStepPane;
  @FXML
  private ComboBox<String> formatCombo;
  @FXML
  private TextField outputPathField;
  @FXML
  private TextField changesetIdField;
  @FXML
  private TextField authorField;
  @FXML
  private TextField commentField;
  @FXML
  private TextArea sqlArea;
  @FXML
  private Label statusLabel;

  public ChangesetAuthoringController(ChangesetAuthoringService changesetAuthoringService) {
    this.changesetAuthoringService = Objects.requireNonNull(
        changesetAuthoringService,
        "changesetAuthoringService is required"
    );
  }

  @FXML
  public void initialize() {
    formatCombo.getItems().setAll("XML", "YAML");
    formatCombo.getSelectionModel().selectFirst();
    outputPathField.setText("db/generated/new-changeset.xml");
    changesetIdField.setText("v5-001");
    authorField.setText("author");
    commentField.setText("Describe the intent");
    sqlArea.setText("ALTER TABLE demo ADD COLUMN region VARCHAR(64);");
    stepIndex = 0;
    showStep(stepIndex);
    statusLabel.setText("Step 1 of 2: Define metadata.");
  }

  @FXML
  public void nextStepAction() {
    if (stepIndex < 1) {
      stepIndex++;
    }
    showStep(stepIndex);
    statusLabel.setText("Step 2 of 2: Review SQL and generate.");
  }

  @FXML
  public void backStepAction() {
    if (stepIndex > 0) {
      stepIndex--;
    }
    showStep(stepIndex);
    statusLabel.setText("Step 1 of 2: Define metadata.");
  }

  @FXML
  public void generateAction() {
    AuthoringFormat format = "YAML".equalsIgnoreCase(formatCombo.getValue())
        ? AuthoringFormat.YAML
        : AuthoringFormat.XML;
    AuthoringRequest request = new AuthoringRequest(
        Path.of(System.getProperty("user.dir", ".")),
        Path.of(outputPathField.getText().trim()),
        format,
        changesetIdField.getText(),
        authorField.getText(),
        commentField.getText(),
        sqlArea.getText()
    );
    Path written = changesetAuthoringService.generateAndValidate(request);
    statusLabel.setText("Generated changeset: " + written);
  }

  private void showStep(int index) {
    boolean metadataVisible = index == 0;
    metadataStepPane.setVisible(metadataVisible);
    metadataStepPane.setManaged(metadataVisible);
    sqlStepPane.setVisible(!metadataVisible);
    sqlStepPane.setManaged(!metadataVisible);
  }
}
