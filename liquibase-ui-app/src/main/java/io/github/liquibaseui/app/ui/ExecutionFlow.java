package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Component;
import io.github.liquibaseui.app.presentation.ExecutionGate;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.service.ExecutionService;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * One execution attempt of the preview panel: confirm a dirty Git tree, then run
 * {@code ExecutionService.execute(plan, true, fingerprint)} off the UI thread. The callbacks run on
 * the UI; typed errors reach the user through {@link BackgroundTasks}.
 */
class ExecutionFlow {

  private final Component owner;
  private final BackgroundTasks backgroundTasks;
  private final ExecutionService executionService;
  private final DirtyTreeConfirmationService dirtyTreeConfirmationService;

  ExecutionFlow(
      Component owner,
      BackgroundTasks backgroundTasks,
      ExecutionService executionService,
      DirtyTreeConfirmationService dirtyTreeConfirmationService
  ) {
    this.owner = Objects.requireNonNull(owner, "owner is required");
    this.backgroundTasks = Objects.requireNonNull(backgroundTasks, "backgroundTasks is required");
    this.executionService = Objects.requireNonNull(executionService, "executionService is required");
    this.dirtyTreeConfirmationService =
        Objects.requireNonNull(dirtyTreeConfirmationService, "dirtyTreeConfirmationService is required");
  }

  /**
   * @param abandoned the dirty-tree confirmation was cancelled or Git was unreadable: nothing ran
   * @param failed    the execution did not complete (a typed error was already shown)
   */
  void start(
      Path projectRoot,
      OperationPlan previewed,
      ExecutionGate gate,
      Runnable abandoned,
      Consumer<ExecutionResult> done,
      Runnable failed
  ) {
    DirtyTreeConfirmDialog.confirmBeforeExecute(owner, backgroundTasks, dirtyTreeConfirmationService, projectRoot,
        () -> {
          OperationPlan confirmed = ConfirmedPlans.of(previewed, gate);
          String observedFingerprint = previewed.fingerprint();
          backgroundTasks.run(owner, () -> executionService.execute(confirmed, true, observedFingerprint), done,
              failed);
        }, abandoned);
  }
}
