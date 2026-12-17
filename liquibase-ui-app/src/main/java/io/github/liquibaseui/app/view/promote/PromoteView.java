package io.github.liquibaseui.app.view.promote;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Paragraph;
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
import io.github.liquibaseui.app.view.promote.PromoteLoader.Model;
import io.github.liquibaseui.app.view.promote.PromoteLoader.Target;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.port.ApprovalPolicy;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.PromotionGateService;
import io.github.liquibaseui.core.service.StatusService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Promote DDL (mockup 3, FR-V7-11, AC14): pick a target environment, see the promotion gate against
 * its predecessor row by row, then preview and execute the promotion of the promotable changesets
 * through the shared {@link PreviewExecutePanel}. A gap or checksum drift can be overridden only
 * with a reason (audited); target drift and an unreadable predecessor cannot. The approval policy
 * judges each previewed plan; while it withholds approval, Promote stays disabled.
 *
 * <p>The gate is evaluated off the UI thread on each visit, target change, override change and
 * after an execution. Every role may promote (FR-V7-03).
 */
@Route(value = "promote", layout = MainLayout.class)
@PermitAll
public class PromoteView extends VerticalLayout implements HasDynamicTitle {

  static final int NOTIFICATION_DURATION_MS = 5000;

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final PromoteLoader loader;
  private final OperationPlanner operationPlanner;
  private final ApprovalPolicy approvalPolicy;
  private final Paragraph emptyState = new Paragraph();
  private final TargetBar targetBar = new TargetBar();
  private final PrefixCard prefix = new PrefixCard(this::openOverride, this::removeOverride);
  private final GateList gateList = new GateList(this::openOverride);
  private final PreviewExecutePanel panel;
  private Project project;
  private LogicalDatabase logicalDatabase;
  private Optional<String> overrideReason = Optional.empty();
  private BackgroundTasks.Handle loading = BackgroundTasks.Handle.NONE;

  public PromoteView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      ChangelogService changelogService,
      StatusService statusService,
      PromotionGateService promotionGateService,
      EnvironmentService environmentService,
      OperationPlanner operationPlanner,
      ExecutionService executionService,
      DirtyTreeConfirmationService dirtyTreeConfirmationService,
      ApprovalPolicy approvalPolicy
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.loader = new PromoteLoader(changelogService, statusService, promotionGateService, environmentService);
    this.operationPlanner = operationPlanner;
    this.approvalPolicy = approvalPolicy;
    this.panel = new PreviewExecutePanel(backgroundTasks, executionService, dirtyTreeConfirmationService);
    setId("screen-promote");
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    emptyState.setId("promote-empty");
    emptyState.setVisible(false);
    targetBar.toggle().addValueChangeListener(event -> {
      if (event.getValue() != null) {
        overrideReason = Optional.empty();
        reload();
      }
    });
    panel.placeActionsIn(prefix.actionSlot());
    panel.setOnPreviewed(this::judgeApproval);
    panel.setOnExecuted(this::executed);
    showContent(false);
    add(emptyState, targetBar, prefix, gateList, panel);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("promote").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    project = projectSession.project().orElse(null);
    logicalDatabase = projectSession.selectedLogicalDatabase().orElse(null);
    if (project == null || logicalDatabase == null) {
      showEmpty(project == null ? null : "promote.noLogicalDatabase");
      return;
    }
    List<Target> available = loader.targets(project, logicalDatabase);
    if (available.isEmpty()) {
      showEmpty("promote.noConnections");
      return;
    }
    emptyState.setVisible(false);
    targetBar.setVisible(true);
    targetBar.setTargets(available, loader.defaultTarget(project, logicalDatabase, available,
        projectSession.selectedConnection().map(connection -> connection.id())));
  }

  private void reload() {
    Target target = targetBar.value();
    Optional<Path> root = projectSession.root();
    if (target == null || root.isEmpty() || project == null || logicalDatabase == null) {
      return;
    }
    projectSession.selectConnection(target.connection().id());
    targetBar.showProtection(target);
    targetBar.showGateSource(loader.predecessor(project, logicalDatabase, target), target);
    showContent(false);
    panel.clearTarget();
    loading.cancel();
    Project snapshot = project;
    LogicalDatabase database = logicalDatabase;
    Optional<String> reason = overrideReason;
    loading = backgroundTasks.run(this, () -> loader.load(snapshot, root.get(), database, target, reason),
        model -> show(model, root.get()));
  }

  private void show(Model model, Path root) {
    if (!model.target().equals(targetBar.value())) {
      return;
    }
    prefix.show(model);
    gateList.show(model.rows(), model.overridable());
    int promotable = model.promotableCount();
    ConnectionId connectionId = model.target().connection().id();
    String reason = model.overrideReason().orElse(null);
    panel.setTarget(root, model.target().connection(), model.target().environment().protectedEnvironment());
    panel.setPlanner(() -> operationPlanner.planPromotion(connectionId, promotable, reason));
    panel.setApprovalGranted(true);
    panel.setExecuteText(getTranslation("promote.execute", promotable));
    panel.setPreviewAllowed(promotable > 0);
    showContent(true);
  }

  /** The approval policy judges the previewed plan; a withheld approval keeps Promote disabled. */
  private void judgeApproval(OperationPlan plan) {
    boolean approved = approvalPolicy.evaluate(plan).approved();
    prefix.showApproval(approved);
    panel.setApprovalGranted(approved);
  }

  private void executed(ExecutionResult result) {
    Notification notification = new Notification(getTranslation(
        result.success() ? "preview.result.success" : "preview.result.failed",
        result.operationId().value().toString()), NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(result.success() ? NotificationVariant.SUCCESS : NotificationVariant.ERROR);
    notification.open();
    overrideReason = Optional.empty();
    reload();
  }

  private void openOverride() {
    Target target = targetBar.value();
    if (target == null) {
      return;
    }
    new OverrideDialog(target.connection().name(), reason -> {
      overrideReason = Optional.of(reason);
      reload();
    }).open();
  }

  private void removeOverride() {
    overrideReason = Optional.empty();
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
    prefix.setVisible(visible);
    panel.setVisible(visible);
    gateList.setVisible(visible);
  }
}
