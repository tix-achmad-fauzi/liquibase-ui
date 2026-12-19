package io.github.liquibaseui.app.view.rollback;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.presentation.ExecutionGate;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.SegmentedToggle;
import io.github.liquibaseui.app.ui.PreviewExecutePanel;
import io.github.liquibaseui.app.ui.Toasts;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.StatusService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Rollback (mockup 5, FR-V7-11, AC15): pick a target connection and a method (count, tag or date),
 * see which applied DDL changesets the rollback covers, then preview and execute it through the
 * shared {@link PreviewExecutePanel}. Any scoped changeset without a defined, supported rollback
 * blocks the rollback: Preview and Execute stay disabled and the honesty footer says why
 * ({@code RollbackService} refuses such a plan as well). Every role may roll back (FR-V7-03).
 */
@Route(value = "rollback", layout = MainLayout.class)
@PermitAll
public class RollbackView extends VerticalLayout implements HasDynamicTitle {


  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final EnvironmentService environmentService;
  private final StatusService statusService;
  private final RollbackScopeLoader loader;
  private final Paragraph emptyState = new Paragraph();
  private final SegmentedToggle<DatabaseConnection> targets =
      new SegmentedToggle<>(getTranslation("rollback.target"), List.of(), DatabaseConnection::name);
  private final RollbackTargetInput targetInput = new RollbackTargetInput(this::reload);
  private final Div targetRow = new Div();
  private final RollbackScopeList list = new RollbackScopeList();
  private final Banner blocked = new Banner(Banner.Kind.ERROR, getTranslation("rollback.blocked"));
  private final PreviewExecutePanel panel;
  private final Div actionRow = new Div();
  private final Paragraph footer = new Paragraph();
  private Project project;
  private LogicalDatabase logicalDatabase;
  private BackgroundTasks.Handle loading = BackgroundTasks.Handle.NONE;
  private BackgroundTasks.Handle loadingSql = BackgroundTasks.Handle.NONE;

  public RollbackView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      StatusService statusService,
      RollbackService rollbackService,
      EnvironmentService environmentService,
      ExecutionService executionService,
      DirtyTreeConfirmationService dirtyTreeConfirmationService
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.environmentService = environmentService;
    this.statusService = statusService;
    this.loader = new RollbackScopeLoader(statusService, rollbackService);
    this.panel = new PreviewExecutePanel(backgroundTasks, executionService, dirtyTreeConfirmationService);
    setId("screen-rollback");
    addClassNames("lbui-page", "lbui-page--narrow");
    setPadding(false);
    setSpacing(false);
    emptyState.setId("rollback-empty");
    emptyState.setVisible(false);
    targets.setId("rollback-target");
    targets.setItemLabelGenerator(DatabaseConnection::name);
    targets.addValueChangeListener(event -> {
      if (event.getValue() != null) {
        targetChanged(event.getValue());
      }
    });
    Span targetLabel = new Span(getTranslation("rollback.target"));
    targetLabel.addClassName("lbui-labelled-label");
    Div targetGroup = new Div(targetLabel, targets);
    targetGroup.addClassName("lbui-labelled");
    // Top-aligned so the captions share one top edge; the tag and date helper text hangs below its input.
    targetRow.addClassNames("lbui-target-bar", "lbui-target-bar--top");
    targetRow.add(targetGroup, targetInput);
    blocked.getElement().setAttribute("id", "rollback-blocked");
    footer.setId("rollback-honesty");
    footer.addClassName("lbui-text-tertiary");
    footer.setText(getTranslation("rollback.honesty"));
    actionRow.addClassName("lbui-action-row");
    panel.placeActionsIn(actionRow);
    panel.setExecuteText(getTranslation("rollback.execute"));
    panel.setOnExecuted(this::executed);
    showContent(false);
    add(emptyState, targetRow, list, blocked, actionRow, panel, footer);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("rollback").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    project = projectSession.project().orElse(null);
    logicalDatabase = projectSession.selectedLogicalDatabase().orElse(null);
    if (project == null || logicalDatabase == null) {
      showEmpty(project == null ? null : "rollback.noLogicalDatabase");
      return;
    }
    List<DatabaseConnection> connections = RollbackTargets.byRank(environmentService, project, logicalDatabase);
    if (connections.isEmpty()) {
      showEmpty("rollback.noConnections");
      return;
    }
    emptyState.setVisible(false);
    targetRow.setVisible(true);
    targets.setItems(connections);
    targets.setValue(projectSession.selectedConnection().filter(connections::contains).orElse(connections.getFirst()));
  }

  private void targetChanged(DatabaseConnection target) {
    Optional<Path> root = projectSession.root();
    if (root.isEmpty()) {
      return;
    }
    projectSession.selectConnection(target.id());
    panel.setTarget(root.get(), target, RollbackTargets.isProtected(project, target));
    reload();
    targetInput.loadTagSuggestions(backgroundTasks, statusService, target.id());
  }

  /**
   * Reads the applied changesets and the scope of the entered target. The panel previews exactly
   * that target; while the scope is loading, empty or blocked, nothing can be previewed.
   */
  private void reload() {
    DatabaseConnection target = targets.getValue();
    if (target == null || project == null) {
      return;
    }
    Optional<RollbackTarget> rollbackTarget = targetInput.target();
    panel.setPreviewAllowed(false);
    blocked.setVisible(false);
    loading.cancel();
    loadingSql.cancel();
    ConnectionId connectionId = target.id();
    loading = backgroundTasks.run(this, () -> loader.load(connectionId, rollbackTarget), rows -> {
      if (!current(target, rollbackTarget)) {
        return;
      }
      list.show(rows);
      showContent(true);
      scopeLoaded(connectionId, rollbackTarget);
      loadSql(target, rollbackTarget);
    }, () -> {
      list.show(List.of());
      showContent(true);
    });
  }

  /** Fills in the per-changeset SQL after the rows are shown, so the screen stays usable meanwhile. */
  private void loadSql(DatabaseConnection target, Optional<RollbackTarget> rollbackTarget) {
    if (rollbackTarget.isEmpty() || list.scopeRows().isEmpty()) {
      return;
    }
    ConnectionId connectionId = target.id();
    loadingSql = backgroundTasks.run(this, () -> loader.loadSql(connectionId, rollbackTarget.get()), sql -> {
      if (current(target, rollbackTarget)) {
        list.showSql(sql);
      }
    }, list::sqlFailed);
  }

  private boolean current(DatabaseConnection target, Optional<RollbackTarget> rollbackTarget) {
    return target.equals(targets.getValue()) && rollbackTarget.equals(targetInput.target());
  }

  private void scopeLoaded(ConnectionId connectionId, Optional<RollbackTarget> rollbackTarget) {
    boolean scopeBlocked = ExecutionGate.rollbackBlocked(list.scopeRows());
    blocked.setVisible(scopeBlocked);
    if (rollbackTarget.isEmpty() || list.scopeRows().isEmpty() || scopeBlocked) {
      return;
    }
    RollbackTarget value = rollbackTarget.get();
    panel.setPlanner(() -> loader.plan(connectionId, value));
    panel.setPreviewAllowed(true);
  }

  private void executed(ExecutionResult result) {
    Toasts.show(getTranslation(result.success() ? "preview.result.success" : "preview.result.failed",
        result.operationId().value().toString()),
        result.success() ? NotificationVariant.SUCCESS : NotificationVariant.ERROR);
    reload();
  }

  private void showEmpty(String messageKey) {
    targetRow.setVisible(false);
    showContent(false);
    panel.clearTarget();
    emptyState.setVisible(messageKey != null);
    if (messageKey != null) {
      emptyState.setText(getTranslation(messageKey));
    }
  }

  private void showContent(boolean visible) {
    list.setVisible(visible);
    actionRow.setVisible(visible);
    panel.setVisible(visible);
    footer.setVisible(visible);
    if (!visible) {
      blocked.setVisible(false);
    }
  }
}
