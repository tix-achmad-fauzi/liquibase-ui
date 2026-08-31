package io.github.liquibaseui.app.view;

import io.github.liquibaseui.core.port.DriftDetectionPort;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.service.DriftDetectionService;
import io.github.liquibaseui.engine.liquibase.tools.LiquibaseDriftDetectionAdapter;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

@Component
public class DriftDetectionController {

  private final DriftDetectionService driftDetectionService;

  @FXML
  private TextField expectedUrlField;
  @FXML
  private TextField expectedUsernameField;
  @FXML
  private TextField expectedPasswordField;
  @FXML
  private TextField actualUrlField;
  @FXML
  private TextField actualUsernameField;
  @FXML
  private TextField actualPasswordField;
  @FXML
  private TextArea driftOutputArea;

  public DriftDetectionController() {
    this(new DriftDetectionService(new LiquibaseDriftDetectionAdapter()));
  }

  DriftDetectionController(DriftDetectionService driftDetectionService) {
    this.driftDetectionService = Objects.requireNonNull(driftDetectionService, "driftDetectionService is required");
  }

  @FXML
  public void initialize() {
    if (expectedUrlField.getText() == null || expectedUrlField.getText().isBlank()) {
      expectedUrlField.setText("jdbc:postgresql://localhost:5432/reference");
    }
    if (actualUrlField.getText() == null || actualUrlField.getText().isBlank()) {
      actualUrlField.setText("jdbc:postgresql://localhost:5432/target");
    }
    if (expectedUsernameField.getText() == null || expectedUsernameField.getText().isBlank()) {
      expectedUsernameField.setText("postgres");
    }
    if (actualUsernameField.getText() == null || actualUsernameField.getText().isBlank()) {
      actualUsernameField.setText("postgres");
    }
    driftOutputArea.setText("Run drift detection to compare expected and actual schemas.");
  }

  @FXML
  public void detectDriftAction() {
    DriftDetectionPort.DriftReport report = driftDetectionService.detect(new DriftDetectionPort.DriftRequest(
        jdbc(expectedUrlField, expectedUsernameField, expectedPasswordField),
        jdbc(actualUrlField, actualUsernameField, actualPasswordField),
        null
    ));
    StringBuilder output = new StringBuilder(report.summary());
    for (DriftDetectionPort.DriftItem item : report.items()) {
      output.append('\n')
          .append("- ")
          .append(item.objectType())
          .append(": ")
          .append(item.objectName());
    }
    driftOutputArea.setText(output.toString());
  }

  private static SchemaToolsPort.JdbcConnection jdbc(TextField url, TextField username, TextField password) {
    return new SchemaToolsPort.JdbcConnection(
        normalized(url.getText()),
        normalized(username.getText()),
        password.getText() == null ? "" : password.getText()
    );
  }

  private static String normalized(String value) {
    if (value == null || value.trim().isEmpty()) {
      throw new IllegalArgumentException("Connection field is required");
    }
    return value.trim();
  }
}
