package io.github.liquibaseui.app.view.datafixes;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.PreviewExecutePanel;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.StatusService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Data fixes (mockup 4, FR-V7-11, AC15): pick a target connection, select the next pending DML
 * changesets, preview and run them through the shared {@link PreviewExecutePanel}. Data fixes are
 * ungated: no promotion state is consulted, and they are tracked in {@code DATABASECHANGELOG_DML}.
 * Run is disabled while nothing is selected. Every role may run data fixes (FR-V7-03).
 */
@Route(value = "data-fixes", layout = MainLayout.class)
@PermitAll
public class DataFixesView extends VerticalLayout implements HasDynamicTitle {

  static final int NOTIFICATION_DURATION_MS = 5000;

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final DataFixLoader loader;
  private final OperationPlanner operationPlanner;
  private final EnvironmentService environmentService;
  private final Paragraph emptyState = new Paragraph();
  private final DataFixTargetBar targetBar = new DataFixTargetBar(DataFixLoader.TRACKING_TABLE);
  private final DataFixList list = new DataFixList(this::selectionChanged);
  private final Span selectionCount = new Span();
  private final PreviewExecutePanel panel;
  private final Div actionRow = new Div();
  private Project project;
  private LogicalDatabase logicalDatabase;
  private BackgroundTasks.Handle loading = BackgroundTasks.Handle.NONE;

  public DataFixesView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      ChangelogService changelogService,
      StatusService statusService,
      EnvironmentService environmentService,
      OperationPlanner operationPlanner,
      ExecutionService executionService,
      DirtyTreeConfirmationService dirtyTreeConfirmationService
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.loader = new DataFixLoader(changelogService, statusService);
    this.operationPlanner = operationPlanner;
    this.environmentService = environmentService;
    this.panel = new PreviewExecutePanel(backgroundTasks, executionService, dirtyTreeConfirmationService);
    setId("screen-data-fixes");
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    emptyState.setId("datafixes-empty");
    emptyState.setVisible(false);
    targetBar.toggle().addValueChangeListener(event -> {
      if (event.getValue() != null) {
        reload();
      }
    });
    selectionCount.setId("datafixes-selection-count");
    selectionCount.addClassName("lbui-text-secondary");
    actionRow.addClassName("lbui-action-row");
    panel.placeActionsIn(actionRow);
    panel.setOnExecuted(this::executed);
    showContent(false);
    add(emptyState, targetBar, list, selectionCount, actionRow, panel);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("data-fixes").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    project = projectSession.project().orElse(null);
    logicalDatabase = projectSession.selectedLogicalDatabase().orElse(null);
    if (project == null || logicalDatabase == null) {
      showEmpty(project == null ? null : "datafixes.noLogicalDatabase");
      return;
    }
    if (logicalDatabase.changelogs().dmlRootOptional().isEmpty()) {
      showEmpty("datafixes.noDmlChangelog");
      return;
    }
    List<DatabaseConnection> connections = DataFixTargets.byRank(environmentService, project, logicalDatabase);
    if (connections.isEmpty()) {
      showEmpty("datafixes.noConnections");
      return;
    }
    emptyState.setVisible(false);
    targetBar.setVisible(true);
    targetBar.setTargets(connections,
        projectSession.selectedConnection().filter(connections::contains).orElse(connections.getFirst()));
  }

  private void reload() {
    DatabaseConnection target = targetBar.value();
    Optional<Path> root = projectSession.root();
    Optional<Path> dml = Optional.ofNullable(logicalDatabase).flatMap(database -> database.changelogs().dmlRootOptional());
    if (target == null || root.isEmpty() || dml.isEmpty()) {
      return;
    }
    projectSession.selectConnection(target.id());
    showContent(false);
    boolean protectedTarget = DataFixTargets.isProtected(project, target);
    targetBar.showProtection(target, protectedTarget);
    panel.setTarget(root.get(), target, protectedTarget);
    loading.cancel();
    ConnectionId connectionId = target.id();
    loading = backgroundTasks.run(this, () -> loader.load(root.get(), dml.get(), connectionId), rows -> {
      if (!target.equals(targetBar.value())) {
        return;
      }
      list.show(dml.get(), rows);
      selectionChanged();
      showContent(true);
    });
  }

  /** The panel previews exactly the selection: a changed selection clears any preview. */
  private void selectionChanged() {
    DatabaseConnection target = targetBar.value();
    int count = list.selection().count();
    selectionCount.setText(getTranslation("datafixes.selected", count, list.selection().pendingCount()));
    panel.setExecuteText(getTranslation("datafixes.run", count));
    if (target != null && count > 0) {
      ConnectionId connectionId = target.id();
      panel.setPlanner(() -> operationPlanner.planDmlUpdate(connectionId, count));
    }
    panel.setPreviewAllowed(count > 0);
  }

  private void executed(ExecutionResult result) {
    Notification notification = new Notification(getTranslation(
        result.success() ? "preview.result.success" : "preview.result.failed",
        result.operationId().value().toString()), NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(result.success() ? NotificationVariant.SUCCESS : NotificationVariant.ERROR);
    notification.open();
    reload();
  }

  private void showEmpty(String messageKey) {
    targetBar.setVisible(false);
    showContent(false);
    panel.clearTarget();
    emptyState.setVisible(messageKey != null);
    if (messageKey != null) {
      emptyState.setText(getTranslation(messageKey));
    }
  }

  private void showContent(boolean visible) {
    list.setVisible(visible);
    selectionCount.setVisible(visible);
    actionRow.setVisible(visible);
    panel.setVisible(visible);
  }
}
