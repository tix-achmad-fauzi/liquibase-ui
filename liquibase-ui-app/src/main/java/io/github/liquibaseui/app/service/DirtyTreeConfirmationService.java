package io.github.liquibaseui.app.service;

import io.github.liquibaseui.core.port.GitStatusPort;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Asks for confirmation before execution when the project's Git working tree is dirty (AC19).
 *
 * <p>Two steps, because reading Git status is blocking I/O and the confirmation is a dialog:
 * <ol>
 *   <li>{@link #inspect(Path)} reads the status of the session's project root. Call it from a
 *       {@code BackgroundTasks} lambda, never on the UI thread.</li>
 *   <li>{@link #confirmBeforeExecute} runs on the UI thread: a clean tree proceeds at once; a
 *       dirty tree asks the {@link ConfirmationPrompt} and proceeds only on confirmation.</li>
 * </ol>
 *
 * <p>The project root always comes from the caller ({@code ProjectSession}), never from
 * {@code user.dir} (docs/v7/TECH.md §10). The scope is the whole project folder, the same scope as
 * the sidebar's uncommitted badge.
 */
@Component
public class DirtyTreeConfirmationService {

  private final GitStatusPort gitStatusPort;

  public DirtyTreeConfirmationService(GitStatusPort gitStatusPort) {
    this.gitStatusPort = Objects.requireNonNull(gitStatusPort, "gitStatusPort is required");
  }

  /** Reads the Git status of {@code projectRoot}. Blocking: run it off the UI thread. */
  public GitStatusPort.GitStatus inspect(Path projectRoot) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    return gitStatusPort.status(projectRoot, List.of(projectRoot));
  }

  /**
   * Runs {@code proceed} when the tree is clean; otherwise asks {@code prompt} and runs
   * {@code proceed} on confirmation or {@code cancelled} on cancellation.
   */
  public void confirmBeforeExecute(
      GitStatusPort.GitStatus status,
      ConfirmationPrompt prompt,
      Runnable proceed,
      Runnable cancelled
  ) {
    Objects.requireNonNull(status, "status is required");
    Objects.requireNonNull(prompt, "prompt is required");
    Objects.requireNonNull(proceed, "proceed is required");
    Objects.requireNonNull(cancelled, "cancelled is required");
    if (!status.dirty()) {
      proceed.run();
      return;
    }
    prompt.ask(status.uncommittedCount(), proceed, cancelled);
  }

  /** Asks the user whether to execute despite uncommitted changes; answers through a callback. */
  @FunctionalInterface
  public interface ConfirmationPrompt {

    /** Calls exactly one of {@code onConfirm} or {@code onCancel} once the user has answered. */
    void ask(int uncommittedCount, Runnable onConfirm, Runnable onCancel);
  }
}
