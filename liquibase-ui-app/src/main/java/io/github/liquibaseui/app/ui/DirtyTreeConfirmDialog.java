package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService.ConfirmationPrompt;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Confirmation dialog shown before an execute when the project's Git working tree has uncommitted
 * changes (AC19). Confirm proceeds; Cancel, Escape and closing the dialog do not.
 *
 * <p>{@link #confirmBeforeExecute} is the entry point for execute buttons: it reads the Git status
 * through {@link BackgroundTasks} and opens the dialog only for a dirty tree.
 */
public class DirtyTreeConfirmDialog extends ConfirmDialog {

  private final Runnable onConfirm;
  private final Runnable onCancel;
  private boolean answered;

  public DirtyTreeConfirmDialog(int uncommittedCount, Runnable onConfirm, Runnable onCancel) {
    this.onConfirm = Objects.requireNonNull(onConfirm, "onConfirm is required");
    this.onCancel = Objects.requireNonNull(onCancel, "onCancel is required");
    setId("dirty-tree-dialog");
    addClassName("lbui-confirm-dialog");
    setHeader(getTranslation("dirtyTree.header"));
    setText(getTranslation("dirtyTree.text", uncommittedCount));
    setConfirmText(getTranslation("dirtyTree.confirm"));
    setConfirmButtonTheme("error primary");
    setCancelable(true);
    setCancelText(getTranslation("dirtyTree.cancel"));
    setCloseOnEsc(true);
    addConfirmListener(event -> answer(this.onConfirm));
    addCancelListener(event -> answer(this.onCancel));
    addClosedListener(event -> answer(this.onCancel));
  }

  /** The prompt for {@link DirtyTreeConfirmationService}: opens one dialog per question. */
  public static ConfirmationPrompt prompt() {
    return (uncommittedCount, onConfirm, onCancel) ->
        new DirtyTreeConfirmDialog(uncommittedCount, onConfirm, onCancel).open();
  }

  /**
   * Reads the Git status of {@code projectRoot} off the UI thread, then runs {@code proceed} for a
   * clean tree or asks first for a dirty one. A Git failure shows the mapped error and runs
   * {@code cancelled}, so execution never proceeds unconfirmed.
   */
  public static BackgroundTasks.Handle confirmBeforeExecute(
      Component owner,
      BackgroundTasks backgroundTasks,
      DirtyTreeConfirmationService service,
      Path projectRoot,
      Runnable proceed,
      Runnable cancelled
  ) {
    Objects.requireNonNull(service, "service is required");
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(proceed, "proceed is required");
    Objects.requireNonNull(cancelled, "cancelled is required");
    return backgroundTasks.run(
        owner,
        () -> service.inspect(projectRoot),
        status -> service.confirmBeforeExecute(status, prompt(), proceed, cancelled),
        cancelled
    );
  }

  private void answer(Runnable callback) {
    if (!answered) {
      answered = true;
      callback.run();
    }
  }
}
