package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** The environment, logical database and engine selectors of the connection form, and its header actions. */
final class ConnectionSelectors {

  final ComboBox<EnvironmentId> environment = new ComboBox<>();
  final ComboBox<LogicalDatabaseId> logicalDatabase = new ComboBox<>();
  final ComboBox<EngineType> engineType = new ComboBox<>();
  private final UnaryOperator<String> translate;

  ConnectionSelectors(UnaryOperator<String> translate) {
    this.translate = translate;
    environment.setId("connection-environment");
    environment.setLabel(translate.apply("connections.form.environment"));
    logicalDatabase.setId("connection-logicalDatabase");
    logicalDatabase.setLabel(translate.apply("connections.form.logicalDatabase"));
    engineType.setId("connection-engineType");
    engineType.setLabel(translate.apply("connections.form.engineType"));
    engineType.setItems(EngineType.values());
    engineType.setItemLabelGenerator(this::engineLabel);
  }

  /** Item sets: the project's environments (by rank) and logical databases. */
  void setChoices(Project project, List<Environment> environmentsByRank) {
    Map<EnvironmentId, String> environmentNames = environmentsByRank.stream()
        .collect(Collectors.toMap(Environment::id, Environment::name));
    environment.setItems(environmentsByRank.stream().map(Environment::id).toList());
    environment.setItemLabelGenerator(id -> environmentNames.getOrDefault(id, "?"));
    Map<LogicalDatabaseId, String> databaseNames = project.logicalDatabases().stream()
        .collect(Collectors.toMap(LogicalDatabase::id, LogicalDatabase::name));
    logicalDatabase.setItems(project.logicalDatabases().stream().map(LogicalDatabase::id).toList());
    logicalDatabase.setItemLabelGenerator(id -> databaseNames.getOrDefault(id, "?"));
  }

  PasswordField configurePassword(PasswordField password) {
    password.setId("connection-password");
    password.setLabel(translate.apply("connections.form.password"));
    password.setHelperText(translate.apply("connections.form.password.helper"));
    password.setRevealButtonVisible(false);
    return password;
  }

  String engineLabel(EngineType type) {
    return translate.apply("connections.engine." + type.name());
  }

  /** Header actions: engine badge, Test and (when editable) Save. */
  HorizontalLayout actions(Pill engineBadge, boolean editable, Runnable onTest, Runnable onSave) {
    Button testButton = new Button(translate.apply("connections.form.test"), event -> onTest.run());
    testButton.setId("connection-test");
    testButton.addClassName("lbui-button--primary-outline");
    HorizontalLayout actions = new HorizontalLayout(engineBadge, testButton);
    if (editable) {
      Button saveButton = new Button(translate.apply("connections.form.save"), event -> onSave.run());
      saveButton.setId("connection-save");
      saveButton.addThemeVariants(ButtonVariant.AURA_PRIMARY);
      actions.add(saveButton);
    }
    return actions;
  }
}
