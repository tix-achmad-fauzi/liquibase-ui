package io.github.liquibaseui.app.view;

import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.service.SchemaToolsService;
import io.github.liquibaseui.engine.liquibase.tools.LiquibaseSchemaToolsAdapter;
import java.nio.file.Path;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

@Component
public class SchemaDiffController {

  private final SchemaToolsService schemaToolsService;

  @FXML
  private TextField referenceUrlField;
  @FXML
  private TextField referenceUsernameField;
  @FXML
  private TextField referencePasswordField;
  @FXML
  private TextField targetUrlField;
  @FXML
  private TextField targetUsernameField;
  @FXML
  private TextField targetPasswordField;
  @FXML
  private TextField outputPathField;
  @FXML
  private TextArea outputTextArea;

  public SchemaDiffController() {
    this(new SchemaToolsService(new LiquibaseSchemaToolsAdapter()));
  }

  SchemaDiffController(SchemaToolsService schemaToolsService) {
    this.schemaToolsService = Objects.requireNonNull(schemaToolsService, "schemaToolsService is required");
  }

  @FXML
  public void initialize() {
    if (referenceUrlField.getText() == null || referenceUrlField.getText().isBlank()) {
      referenceUrlField.setText("jdbc:postgresql://localhost:5432/reference");
    }
    if (referenceUsernameField.getText() == null || referenceUsernameField.getText().isBlank()) {
      referenceUsernameField.setText("postgres");
    }
    if (targetUrlField.getText() == null || targetUrlField.getText().isBlank()) {
      targetUrlField.setText("jdbc:postgresql://localhost:5432/target");
    }
    if (targetUsernameField.getText() == null || targetUsernameField.getText().isBlank()) {
      targetUsernameField.setText("postgres");
    }
    if (outputPathField.getText() == null || outputPathField.getText().isBlank()) {
      outputPathField.setText("db/generated/changelog.xml");
    }
    outputTextArea.setText("Schema tools ready.");
  }

  @FXML
  public void runDiffAction() {
    SchemaToolsPort.SchemaDiffResult result = schemaToolsService.diff(new SchemaToolsPort.SchemaDiffRequest(
        jdbc(referenceUrlField, referenceUsernameField, referencePasswordField),
        jdbc(targetUrlField, targetUsernameField, targetPasswordField),
        null
    ));
    outputTextArea.setText(result.summary() + "\n\n" + String.join("\n", result.lines()));
  }

  @FXML
  public void planGenerateChangelogAction() {
    SchemaToolsPort.GenerateChangelogPlan plan = schemaToolsService.planGenerateChangelog(new SchemaToolsPort.GenerateChangelogRequest(
        jdbc(targetUrlField, targetUsernameField, targetPasswordField),
        Path.of(System.getProperty("user.dir", ".")),
        Path.of(outputPathField.getText().trim())
    ));
    outputTextArea.setText(plan.previewText());
  }

  @FXML
  public void generateChangelogAction() {
    SchemaToolsPort.GenerateChangelogResult result = schemaToolsService.generateChangelog(new SchemaToolsPort.GenerateChangelogRequest(
        jdbc(targetUrlField, targetUsernameField, targetPasswordField),
        Path.of(System.getProperty("user.dir", ".")),
        Path.of(outputPathField.getText().trim())
    ));
    outputTextArea.setText(result.message());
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
