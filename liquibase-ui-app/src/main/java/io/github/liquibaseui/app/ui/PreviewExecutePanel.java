package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.HasComponents;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import io.github.liquibaseui.app.presentation.ExecutionGate;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.service.ExecutionService;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * The reusable preview/execute panel (FR-V7-10, AC13, AC18, AC19), embedded by Preview & Execute,
 * Promote DDL, Data fixes and Rollback. The host sets a target connection and a planner; Preview runs
 * the planner off the UI thread and shows the redacted SQL ({@link PreviewSqlSection}). Execute is
 * enabled by {@link ExecutionGate} and runs through {@link ExecutionFlow}. A plan serves one
 * execution attempt: afterwards the preview is cleared, so Execute always refers to a current plan.
 */
public class PreviewExecutePanel extends Composite<VerticalLayout> {

  private final BackgroundTasks backgroundTasks;
  private final ExecutionFlow executionFlow;

  private final ProtectedBadge protectedBadge = new ProtectedBadge();
  private final PreviewSqlSection sqlSection = new PreviewSqlSection();
  private final ProtectionSection protection = new ProtectionSection(
      typed -> update(this.gate.withTypedConnectionName(typed)), reason -> update(this.gate.withOverrideReason(reason)));
  private final PreviewActionBar actions = new PreviewActionBar(this::runPreview, this::requestExecution);
  private final ExecutionResultNote result = new ExecutionResultNote();

  private ExecutionGate gate = ExecutionGate.initial();
  private Path projectRoot;
  private DatabaseConnection connection;
  private Callable<OperationPlan> planner;
  private OperationPlan plan;
  private boolean previewAllowed = true;
  private boolean busy;
  private Consumer<ExecutionResult> onExecuted = ignored -> { };
  private Consumer<OperationPlan> onPreviewed = ignored -> { };

  public PreviewExecutePanel(
      BackgroundTasks backgroundTasks,
      ExecutionService executionService,
      DirtyTreeConfirmationService dirtyTreeConfirmationService
  ) {
    this.backgroundTasks = Objects.requireNonNull(backgroundTasks, "backgroundTasks is required");
    this.executionFlow = new ExecutionFlow(getContent(), backgroundTasks, executionService,
        dirtyTreeConfirmationService);
    getContent().setId("preview-execute-panel");
    getContent().setPadding(false);
    getContent().setWidthFull();
    getContent().add(protectedBadge, sqlSection, protection, actions, result);
    refresh();
  }

  /**
   * Moves the Preview and Execute buttons into another container (for example a summary card); the
   * panel keeps owning them, so ids, enablement and the execution flow are unchanged.
   */
  public void placeActionsIn(HasComponents host) {
    host.add(actions);
  }

  /** Targets a connection: clears the preview; a protected environment asks for the typed name. */
  public void setTarget(Path projectRoot, DatabaseConnection connection, boolean protectedEnvironment) {
    this.projectRoot = Objects.requireNonNull(projectRoot, "projectRoot is required");
    this.connection = Objects.requireNonNull(connection, "connection is required");
    gate = gate.withProtectedEnvironment(protectedEnvironment, connection.name()).withTypedConnectionName("");
    protection.setTarget(connection.name(), protectedEnvironment);
    protectedBadge.getContent().setVisible(protectedEnvironment);
    clearPreview();
    result.hide();
  }

  /** Removes the target: nothing can be previewed or executed until a new one is set. */
  public void clearTarget() {
    projectRoot = null;
    connection = null;
    planner = null;
    gate = gate.withProtectedEnvironment(false, "").withTypedConnectionName("");
    protectedBadge.getContent().setVisible(false);
    protection.clearTarget();
    clearPreview();
    result.hide();
  }

  /** The planning work, run off the UI thread on Preview; a changed planner clears the preview. */
  public void setPlanner(Callable<OperationPlan> planner) {
    this.planner = Objects.requireNonNull(planner, "planner is required");
    clearPreview();
  }

  /** Lets the host disable Preview (for example while nothing is selected). Clears the preview. */
  public void setPreviewAllowed(boolean allowed) {
    previewAllowed = allowed;
    clearPreview();
  }

  /** Shows the override reason field and requires a valid reason before Execute (gate override). */
  public void setOverrideReasonRequired(boolean required) {
    protection.setOverrideRequired(required);
    update(gate.withOverrideReasonRequired(required));
  }

  /** Mirrors the approval policy's decision for the current plan. */
  public void setApprovalGranted(boolean granted) {
    update(gate.withApprovalGranted(granted));
  }

  /** Overrides the Execute button caption, for example "Run 3 data fixes". */
  public void setExecuteText(String text) {
    actions.setExecuteText(text);
  }

  /** Called on the UI after an execution returned a result (success or reported failure). */
  public void setOnExecuted(Consumer<ExecutionResult> onExecuted) {
    this.onExecuted = Objects.requireNonNull(onExecuted, "onExecuted is required");
  }

  /** Called on the UI once a plan is shown, before Execute can be enabled (approval policy hook). */
  public void setOnPreviewed(Consumer<OperationPlan> onPreviewed) {
    this.onPreviewed = Objects.requireNonNull(onPreviewed, "onPreviewed is required");
  }

  private void update(ExecutionGate updated) {
    gate = updated;
    refresh();
  }

  private void runPreview() {
    if (!previewPossible()) {
      return;
    }
    Callable<OperationPlan> work = planner;
    busy = true;
    result.hide();
    clearPreview();
    backgroundTasks.run(getContent(), work, this::showPlan, this::idle);
  }

  private void showPlan(OperationPlan planned) {
    busy = false;
    if (connection == null || !planned.connectionId().equals(connection.id())) {
      // The target changed while the plan was being prepared: drop the stale result.
      refresh();
      return;
    }
    plan = planned;
    sqlSection.show(planned);
    onPreviewed.accept(planned);
    update(gate.withPreviewOpened(true));
  }

  private void requestExecution() {
    // Server-side re-check: a disabled button is not a security boundary.
    if (!executePossible()) {
      return;
    }
    busy = true;
    refresh();
    executionFlow.start(projectRoot, plan, gate, this::idle, this::showResult, this::executionFailed);
  }

  /** Preview failed, or the dirty-tree confirmation was cancelled: nothing ran, the preview stays usable. */
  private void idle() {
    busy = false;
    refresh();
  }

  private void executionFailed() {
    busy = false;
    clearPreview();
    result.show(getTranslation("preview.result.notCompleted"), false);
  }

  private void showResult(ExecutionResult executed) {
    busy = false;
    clearPreview();
    String operationId = executed.operationId().value().toString();
    String key = executed.success() ? "preview.result.success" : "preview.result.failed";
    result.show(getTranslation(key, operationId), executed.success());
    onExecuted.accept(executed);
  }

  private void clearPreview() {
    plan = null;
    sqlSection.clear();
    update(gate.withPreviewOpened(false));
  }

  private boolean previewPossible() {
    return planner != null && connection != null && previewAllowed && !busy;
  }

  private boolean executePossible() {
    return plan != null && projectRoot != null && !busy && gate.executionEnabled();
  }

  private void refresh() {
    actions.update(previewPossible(), executePossible());
  }

  /** The SQL as shown, copied and downloaded (redacted). */
  String shownSql() {
    return sqlSection.shownSql();
  }
}
