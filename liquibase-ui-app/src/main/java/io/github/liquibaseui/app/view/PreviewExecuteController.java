package io.github.liquibaseui.app.view;

import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.TextArea;
import org.springframework.stereotype.Component;

@Component
public class PreviewExecuteController {

  @FXML
  private TextArea previewTextArea;

  @FXML
  public void initialize() {
    previewTextArea.setText("-- SQL preview will be shown here");
  }

  public String copyPreviewValue() {
    return previewTextArea.getText();
  }

  public String savePreviewValue() {
    return previewTextArea.getText();
  }

  public void setPreviewText(String previewSql) {
    previewTextArea.setText(Objects.requireNonNull(previewSql, "previewSql is required"));
  }
}
