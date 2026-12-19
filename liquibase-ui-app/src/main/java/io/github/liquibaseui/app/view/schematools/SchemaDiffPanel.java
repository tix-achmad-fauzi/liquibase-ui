package io.github.liquibaseui.app.view.schematools;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.port.SchemaToolsPort.SchemaDiffRequest;
import io.github.liquibaseui.core.port.SchemaToolsPort.SchemaDiffResult;
import io.github.liquibaseui.core.service.SchemaToolsService;
import java.util.List;
import java.util.Objects;

/**
 * Schema diff between two connections of the open project: the target is compared with the
 * reference. Connections are picked from the project, so credentials come from the vault and are
 * never typed here. The diff runs off the request thread; Liquibase's report is shown as is
 * (redacted by the engine).
 */
final class SchemaDiffPanel extends Composite<Panel> {

  private final BackgroundTasks backgroundTasks;
  private final SchemaToolsService schemaToolsService;
  private final ComboBox<DatabaseConnection> reference = new ComboBox<>();
  private final ComboBox<DatabaseConnection> target = new ComboBox<>();
  private final TextField schema = new TextField();
  private final Button run = new Button();
  private final Badge outcome = new Badge();
  private final Pre report = new Pre();
  private Div codeBlock;
  private boolean running;

  SchemaDiffPanel(BackgroundTasks backgroundTasks, SchemaToolsService schemaToolsService) {
    this.backgroundTasks = Objects.requireNonNull(backgroundTasks, "backgroundTasks is required");
    this.schemaToolsService = Objects.requireNonNull(schemaToolsService, "schemaToolsService is required");
    setId("schema-diff");
    connectionField(reference, "schema-diff-reference", "schema.diff.reference");
    connectionField(target, "schema-diff-target", "schema.diff.target");
    reference.setWidth("220px");
    target.setWidth("220px");
    schema.setWidth("240px");
    schema.setId("schema-diff-schema");
    schema.setLabel(getTranslation("schema.diff.schema"));
    schema.setHelperText(getTranslation("schema.diff.schema.helper"));
    schema.addThemeName("helper-above-field");
    run.setId("schema-diff-run");
    run.setText(getTranslation("schema.diff.run"));
    run.addClassName("lbui-button--primary-outline");
    run.addClickListener(event -> runDiff());
    HorizontalLayout inputs = new HorizontalLayout(reference, target, schema, run);
    inputs.setAlignItems(FlexComponent.Alignment.END);
    inputs.setWrap(true);
    inputs.setPadding(false);
    outcome.setId("schema-diff-outcome");
    report.setId("schema-diff-report");
    report.addClassName("lbui-mono");
    Div code = new Div(report);
    code.addClassName("lbui-code");
    code.getElement().setAttribute("id", "schema-diff-code");
    codeBlock = code;
    showResult(null);
    outcome.addClassName("lbui-chip");
    Paragraph intro = new Paragraph(getTranslation("schema.diff.text"));
    intro.addClassName("lbui-intro");
    VerticalLayout body = new VerticalLayout(intro, inputs, codeBlock);
    body.setPadding(false);
    body.addClassName("lbui-panel-body");
    getContent().setTitle(getTranslation("schema.diff.title"));
    getContent().setActions(outcome);
    getContent().add(body);
    refreshRun();
  }

  void setConnections(List<DatabaseConnection> connections) {
    reference.setItems(connections);
    target.setItems(connections);
  }

  private void connectionField(ComboBox<DatabaseConnection> field, String id, String labelKey) {
    field.setId(id);
    field.setLabel(getTranslation(labelKey));
    field.setItemLabelGenerator(DatabaseConnection::name);
    field.addValueChangeListener(event -> {
      showResult(null);
      refreshRun();
    });
  }

  private void refreshRun() {
    run.setEnabled(!running && reference.getValue() != null && target.getValue() != null
        && !reference.getValue().id().equals(target.getValue().id()));
  }

  private void runDiff() {
    SchemaDiffRequest request = new SchemaDiffRequest(reference.getValue().id(), target.getValue().id(), schema.getValue());
    running = true;
    refreshRun();
    showResult(null);
    backgroundTasks.run(this, () -> schemaToolsService.diff(request), result -> {
      running = false;
      showResult(result);
      refreshRun();
    }, () -> {
      running = false;
      refreshRun();
    });
  }

  private void showResult(SchemaDiffResult result) {
    outcome.setVisible(result != null);
    report.setVisible(result != null);
    codeBlock.setVisible(result != null);
    if (result == null) {
      return;
    }
    outcome.setText(getTranslation(result.hasDifferences() ? "schema.diff.differences" : "schema.diff.equal"));
    outcome.removeThemeVariants(BadgeVariant.WARNING, BadgeVariant.SUCCESS);
    outcome.addThemeVariants(result.hasDifferences() ? BadgeVariant.WARNING : BadgeVariant.SUCCESS);
    outcome.getElement().setAttribute("data-outcome", result.hasDifferences() ? "differences" : "equal");
    outcome.getElement().setAttribute("data-state", result.hasDifferences() ? "CHECKSUM_DRIFT" : "DEPLOYED");
    report.setText(String.join("\n", result.lines()));
  }
}
