package io.github.liquibaseui.app.view.preview;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.PreviewExecutePanel;
import io.github.liquibaseui.app.ui.SegmentedToggle;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.OperationPlanner;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Preview &amp; Execute (FR-V7-10, AC13): pick a connection of the selected logical database and an
 * operation (DDL or DML update), preview the SQL Liquibase would run, then execute it through the
 * shared {@link PreviewExecutePanel}. Every role may preview and execute (FR-V7-03).
 */
@Route(value = "preview", layout = MainLayout.class)
@PermitAll
public class PreviewView extends VerticalLayout implements HasDynamicTitle {

  private final ProjectSession projectSession;
  private final PreviewPlans plans;
  private final Paragraph emptyState = new Paragraph();
  private final SegmentedToggle<DatabaseConnection> connection;
  private final SegmentedToggle<OperationType> operation;
  private final HorizontalLayout selectorRow = new HorizontalLayout();
  private final Panel selectors = new Panel();
  private final PreviewExecutePanel panel;
  private Project project;

  public PreviewView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      OperationPlanner operationPlanner,
      ExecutionService executionService,
      DirtyTreeConfirmationService dirtyTreeConfirmationService
  ) {
    this.projectSession = projectSession;
    this.plans = new PreviewPlans(operationPlanner);
    this.panel = new PreviewExecutePanel(backgroundTasks, executionService, dirtyTreeConfirmationService);
    setId("screen-preview");
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    connection = new SegmentedToggle<>(getTranslation("preview.connection"), List.of(), this::connectionLabel);
    operation = new SegmentedToggle<>(getTranslation("preview.operation"), List.of(),
        type -> getTranslation("preview.operation." + type.name()));
    selectorRow.add(captioned("preview.connection", connection), captioned("preview.operation", operation));
    selectorRow.setWidthFull();
    selectors.add(selectorRow);
    emptyState.setId("preview-empty");
    emptyState.setVisible(false);

    connection.setId("preview-connection");
    connection.addValueChangeListener(event -> targetChanged());
    operation.setId("preview-operation");
    operation.addValueChangeListener(event -> targetChanged());
    selectors.setVisible(false);
    panel.setVisible(false);
    add(emptyState, selectors, panel);
  }

  private Div captioned(String captionKey, SegmentedToggle<?> toggle) {
    Span caption = new Span(getTranslation(captionKey));
    caption.addClassName("lbui-eyebrow");
    Div group = new Div(caption, toggle);
    group.addClassName("lbui-preview-selector");
    return group;
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("preview").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    project = projectSession.project().orElse(null);
    Optional<LogicalDatabase> logicalDatabase = projectSession.selectedLogicalDatabase();
    if (project == null || logicalDatabase.isEmpty()) {
      showEmpty(project == null ? null : "preview.noLogicalDatabase");
      return;
    }
    List<DatabaseConnection> connections = project.connections().stream()
        .filter(candidate -> candidate.logicalDatabaseId().equals(logicalDatabase.get().id()))
        .toList();
    if (connections.isEmpty()) {
      showEmpty("preview.noConnections");
      return;
    }
    List<OperationType> operations = PreviewPlans.OPERATIONS.stream()
        .filter(type -> !type.dml() || logicalDatabase.get().changelogs().dmlRootOptional().isPresent())
        .toList();
    emptyState.setVisible(false);
    selectors.setVisible(true);
    panel.setVisible(true);
    connection.setItems(connections);
    operation.setItems(operations);
    operation.setValue(operations.getFirst());
    connection.setValue(projectSession.selectedConnection().filter(connections::contains).orElse(connections.getFirst()));
  }

  private void showEmpty(String messageKey) {
    selectors.setVisible(false);
    panel.setVisible(false);
    panel.clearTarget();
    emptyState.setVisible(messageKey != null);
    if (messageKey != null) {
      emptyState.setText(getTranslation(messageKey));
    }
  }

  private void targetChanged() {
    DatabaseConnection selected = connection.getValue();
    OperationType type = operation.getValue();
    Optional<Path> root = projectSession.root();
    if (selected == null || type == null || root.isEmpty()) {
      panel.clearTarget();
      return;
    }
    projectSession.selectConnection(selected.id());
    panel.setTarget(root.get(), selected, environment(selected).map(Environment::protectedEnvironment).orElse(false));
    ConnectionId connectionId = selected.id();
    panel.setPlanner(() -> plans.plan(connectionId, type));
  }

  private String connectionLabel(DatabaseConnection candidate) {
    return environment(candidate)
        .map(environment -> getTranslation("preview.connection.item", candidate.name(), environment.name()))
        .orElse(candidate.name());
  }

  private Optional<Environment> environment(DatabaseConnection candidate) {
    if (project == null) {
      return Optional.empty();
    }
    return project.environments().stream()
        .filter(environment -> environment.id().equals(candidate.environmentId()))
        .findFirst();
  }
}
