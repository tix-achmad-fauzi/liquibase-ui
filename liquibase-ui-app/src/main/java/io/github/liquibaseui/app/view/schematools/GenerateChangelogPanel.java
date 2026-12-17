package io.github.liquibaseui.app.view.schematools;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogPlan;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogRequest;
import io.github.liquibaseui.core.service.SchemaToolsService;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Generate a changelog from a project connection's current schema into a file inside the project
 * root. Generating is planned first: the plan names the file and says whether it already exists.
 * Replacing an existing file needs the overwrite box. Any change to the inputs drops the plan.
 * {@link SchemaToolsService} re-checks the path (and the overwrite) when generating.
 */
final class GenerateChangelogPanel extends Composite<Panel> {

  static final String DEFAULT_OUTPUT = "db/generated/changelog.yaml";
  static final int NOTIFICATION_DURATION_MS = 5000;

  private final BackgroundTasks backgroundTasks;
  private final SchemaToolsService schemaToolsService;
  private final ComboBox<DatabaseConnection> source = new ComboBox<>();
  private final TextField output = new TextField();
  private final Button plan = new Button();
  private final Paragraph planText = new Paragraph();
  private final Checkbox overwrite = new Checkbox();
  private final Button generate = new Button();
  private Path projectRoot;
  private GenerateChangelogPlan planned;
  private boolean running;

  GenerateChangelogPanel(BackgroundTasks backgroundTasks, SchemaToolsService schemaToolsService) {
    this.backgroundTasks = Objects.requireNonNull(backgroundTasks, "backgroundTasks is required");
    this.schemaToolsService = Objects.requireNonNull(schemaToolsService, "schemaToolsService is required");
    setId("schema-generate");
    source.setId("schema-generate-source");
    source.setLabel(getTranslation("schema.generate.source"));
    source.setItemLabelGenerator(DatabaseConnection::name);
    source.addValueChangeListener(event -> dropPlan());
    output.setId("schema-generate-output");
    output.setLabel(getTranslation("schema.generate.output"));
    output.setHelperText(getTranslation("schema.generate.output.helper"));
    output.setValue(DEFAULT_OUTPUT);
    output.setMinWidth("20em");
    output.addValueChangeListener(event -> dropPlan());
    plan.setId("schema-generate-plan");
    plan.setText(getTranslation("schema.generate.plan"));
    plan.addClassName("lbui-button--primary-outline");
    plan.addClickListener(event -> runPlan());
    HorizontalLayout inputs = new HorizontalLayout(source, output, plan);
    inputs.setAlignItems(FlexComponent.Alignment.BASELINE);
    inputs.setWrap(true);
    planText.setId("schema-generate-plan-text");
    overwrite.setId("schema-generate-overwrite");
    overwrite.addValueChangeListener(event -> refreshButtons());
    generate.setId("schema-generate-run");
    generate.setText(getTranslation("schema.generate.run"));
    generate.addThemeVariants(ButtonVariant.PRIMARY);
    generate.addClickListener(event -> runGenerate());
    VerticalLayout body = new VerticalLayout(new Paragraph(getTranslation("schema.generate.text")),
        inputs, planText, overwrite, generate);
    body.setPadding(false);
    getContent().setTitle(getTranslation("schema.generate.title"));
    getContent().add(body);
    dropPlan();
  }

  void setProject(Path projectRoot, List<DatabaseConnection> connections) {
    this.projectRoot = projectRoot;
    source.setItems(connections);
  }

  private void runPlan() {
    GenerateChangelogRequest request = request();
    if (request == null) {
      return;
    }
    running = true;
    refreshButtons();
    backgroundTasks.run(this, () -> schemaToolsService.planGenerateChangelog(request), result -> {
      running = false;
      showPlan(result);
    }, () -> {
      running = false;
      refreshButtons();
    });
  }

  private void showPlan(GenerateChangelogPlan result) {
    planned = result;
    String file = result.outputPath().toString();
    planText.setText(getTranslation("schema.generate.planText", file, source.getValue().name()));
    planText.setVisible(true);
    overwrite.setLabel(getTranslation("schema.generate.overwrite", file));
    overwrite.setValue(false);
    overwrite.setVisible(result.overwritesExisting());
    refreshButtons();
  }

  private void runGenerate() {
    GenerateChangelogRequest request = request();
    if (request == null || planned == null) {
      return;
    }
    boolean overwriteConfirmed = overwrite.getValue();
    running = true;
    refreshButtons();
    backgroundTasks.run(this, () -> schemaToolsService.generateChangelog(request, overwriteConfirmed), result -> {
      running = false;
      Notification notification = new Notification(
          getTranslation("schema.generate.done", planned.outputPath().toString()), NOTIFICATION_DURATION_MS);
      notification.addThemeVariants(NotificationVariant.SUCCESS);
      notification.open();
      dropPlan();
    }, () -> {
      running = false;
      refreshButtons();
    });
  }

  /** The request for the current inputs, or null (with a notification) when they are not usable. */
  private GenerateChangelogRequest request() {
    if (projectRoot == null || source.getValue() == null) {
      return null;
    }
    try {
      return new GenerateChangelogRequest(source.getValue().id(), projectRoot, Path.of(output.getValue().trim()));
    } catch (InvalidPathException invalid) {
      Notification.show(getTranslation("error.VALIDATION_FAILED"), NOTIFICATION_DURATION_MS, Notification.Position.BOTTOM_START)
          .addThemeVariants(NotificationVariant.ERROR);
      return null;
    }
  }

  private void dropPlan() {
    planned = null;
    planText.setVisible(false);
    overwrite.setVisible(false);
    overwrite.setValue(false);
    refreshButtons();
  }

  private void refreshButtons() {
    plan.setEnabled(!running && source.getValue() != null && !output.getValue().isBlank());
    generate.setEnabled(!running && planned != null && (!planned.overwritesExisting() || overwrite.getValue()));
  }
}
