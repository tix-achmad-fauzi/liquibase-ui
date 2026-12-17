package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.notification.NotificationVariant;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The ADMIN write actions of the Connections screen: save a connection, import
 * {@code liquibase.properties}, and write the descriptor. Every action re-checks the role
 * server-side; a save is refused when another session changed the file meanwhile (TECH §7.1), and
 * the screen reloads instead. File and vault work runs through {@link BackgroundTasks}.
 */
final class ConnectionWriter {

  private final Component owner;
  private final BackgroundTasks backgroundTasks;
  private final DescriptorFile descriptorFile;
  private final CredentialVault vault;
  private final Notices notices;
  private final BooleanSupplier admin;
  private final Consumer<DescriptorFile.Loaded> apply;
  private FileTime loadedAt;

  ConnectionWriter(Component owner, BackgroundTasks backgroundTasks, DescriptorFile descriptorFile,
      CredentialVault vault, Notices notices, BooleanSupplier admin, Consumer<DescriptorFile.Loaded> apply) {
    this.owner = owner;
    this.backgroundTasks = backgroundTasks;
    this.descriptorFile = descriptorFile;
    this.vault = vault;
    this.notices = notices;
    this.admin = admin;
    this.apply = apply;
  }

  void loaded(FileTime modified) {
    loadedAt = modified;
  }

  /** Server-side role check (hidden buttons are not a security boundary); false = denied. */
  boolean requireAdmin() {
    if (admin.getAsBoolean()) {
      return true;
    }
    notices.error(ErrorCode.ACCESS_DENIED);
    return false;
  }

  void save(Project project, ConnectionForm form, ConnectionList list) {
    if (!requireAdmin()) {
      return;
    }
    try {
      Optional<DatabaseConnection> connection = form.validatedConnection();
      if (connection.isEmpty()) {
        return;
      }
      Project updated = ProjectEdits.withConnection(project, connection.get());
      char[] password = form.typedPassword();
      write(updated, () -> {
        if (password.length > 0) {
          vault.store(connection.get().credentialRef(), password);
        }
      }, () -> {
        form.clearPassword();
        list.select(connection.get().id());
        notices.notify("connections.saved", NotificationVariant.SUCCESS);
      });
    } catch (CoreException exception) {
      notices.error(exception.getCode());
    }
  }

  void importProperties(Path root) {
    if (!requireAdmin()) {
      return;
    }
    backgroundTasks.run(owner, () -> descriptorFile.importProperties(root), imported -> imported.ifPresentOrElse(
        result -> {
          apply.accept(result.loaded());
          notices.show(owner.getTranslation("connections.import.done", result.secretKeys(),
              result.unsupportedKeys()), NotificationVariant.SUCCESS);
        },
        () -> notices.notify("connections.import.missing", NotificationVariant.WARNING)));
  }

  /** Saves {@code updated} unless another session changed the descriptor; then reloads. */
  void write(Project updated, Runnable beforeWrite, Runnable afterSave) {
    FileTime expected = loadedAt;
    backgroundTasks.run(owner, () -> descriptorFile.save(updated, expected, beforeWrite), outcome -> {
      apply.accept(outcome.loaded());
      if (outcome.conflict()) {
        notices.notify("connections.conflict", NotificationVariant.WARNING);
      } else {
        afterSave.run();
      }
    });
  }
}
