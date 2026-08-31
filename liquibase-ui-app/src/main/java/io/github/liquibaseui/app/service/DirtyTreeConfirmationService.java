package io.github.liquibaseui.app.service;

import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.engine.git.JGitGitStatusAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import org.springframework.stereotype.Component;

@Component
public class DirtyTreeConfirmationService {

  private final GitStatusPort gitStatusPort;
  private final ConfirmationPrompt confirmationPrompt;

  public DirtyTreeConfirmationService() {
    this(new JGitGitStatusAdapter(), DirtyTreeConfirmationService::showDirtyTreeDialog);
  }

  public DirtyTreeConfirmationService(GitStatusPort gitStatusPort, ConfirmationPrompt confirmationPrompt) {
    this.gitStatusPort = Objects.requireNonNull(gitStatusPort, "gitStatusPort is required");
    this.confirmationPrompt = Objects.requireNonNull(confirmationPrompt, "confirmationPrompt is required");
  }

  public boolean confirmBeforeExecute() {
    Path projectRoot = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
    List<Path> scopedPaths = resolveDefaultScopedPaths(projectRoot);
    GitStatusPort.GitStatus status = gitStatusPort.status(projectRoot, scopedPaths);
    if (!status.dirty()) {
      return true;
    }
    return confirmationPrompt.confirm(status.uncommittedCount());
  }

  private static List<Path> resolveDefaultScopedPaths(Path projectRoot) {
    Path dbRoot = projectRoot.resolve("db");
    if (Files.isDirectory(dbRoot)) {
      return List.of(dbRoot);
    }
    return List.of();
  }

  private static boolean showDirtyTreeDialog(int uncommittedCount) {
    Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
    alert.setTitle("Uncommitted changes detected");
    alert.setHeaderText("Working tree has uncommitted changes");
    alert.setContentText(
        "Execution uses on-disk files that may differ from the last commit ("
            + uncommittedCount
            + " uncommitted). Continue anyway?"
    );
    Optional<ButtonType> result = alert.showAndWait();
    return result.isPresent() && result.get() == ButtonType.OK;
  }

  @FunctionalInterface
  public interface ConfirmationPrompt {
    boolean confirm(int uncommittedCount);
  }
}
