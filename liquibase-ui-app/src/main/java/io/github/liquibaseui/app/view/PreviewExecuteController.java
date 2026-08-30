package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

@Component
public class PreviewExecuteController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private TextArea previewTextArea;
  @FXML
  private TextField confirmationTextField;
  @FXML
  private TextArea overrideReasonTextArea;
  @FXML
  private Button executeButton;
  @FXML
  private Label protectedBannerLabel;

  public PreviewExecuteController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    previewTextArea.setText("-- SQL preview will be shown here");
    executeButton.disableProperty().bind(stateViewModel.executionEnabledProperty().not());
    protectedBannerLabel.visibleProperty().bind(stateViewModel.protectedEnvironmentProperty());
    protectedBannerLabel.managedProperty().bind(protectedBannerLabel.visibleProperty());
    confirmationTextField.textProperty().bindBidirectional(stateViewModel.typedConnectionNameProperty());
    overrideReasonTextArea.textProperty().bindBidirectional(stateViewModel.overrideReasonProperty());
  }

  public String copyPreviewValue() {
    return previewTextArea.getText();
  }

  public String savePreviewValue() {
    return previewTextArea.getText();
  }

  public void setPreviewText(String previewSql) {
    previewTextArea.setText(Objects.requireNonNull(previewSql, "previewSql is required"));
    stateViewModel.markPreviewOpened();
  }
}
