package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.notification.NotificationVariant;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineCapabilities;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionTester.ConnectionTestResult;
import io.github.liquibaseui.core.service.ConnectionService;
import java.util.Arrays;
import java.util.Optional;

/**
 * Tests the form's connection (saved or not) off the UI thread, with the typed password, else the
 * vault's, and reports the outcome in the list, the detail banner and a toast. The password copy is
 * wiped afterwards, and only the translated error code is shown.
 */
class ConnectionTestRunner {

  private final Component owner;
  private final boolean editable;
  private final ConnectionForm form;
  private final ConnectionList list;
  private final CredentialVault vault;
  private final ConnectionService connectionService;
  private final BackgroundTasks backgroundTasks;
  private final Notices notices;

  ConnectionTestRunner(Component owner, boolean editable, ConnectionForm form, ConnectionList list,
      CredentialVault vault, ConnectionService connectionService, BackgroundTasks backgroundTasks,
      Notices notices) {
    this.owner = owner;
    this.editable = editable;
    this.form = form;
    this.list = list;
    this.vault = vault;
    this.connectionService = connectionService;
    this.backgroundTasks = backgroundTasks;
    this.notices = notices;
  }

  void run() {
    DatabaseConnection connection;
    try {
      Optional<DatabaseConnection> candidate = form.validatedConnection();
      if (candidate.isEmpty()) {
        return;
      }
      connection = candidate.get();
    } catch (CoreException exception) {
      notices.error(exception.getCode());
      return;
    }
    if (!form.capabilities().map(EngineCapabilities::supportsJdbc).orElse(false)) {
      notices.notify("connections.test.unsupported", NotificationVariant.WARNING);
      return;
    }
    char[] typed = editable ? form.typedPassword() : new char[0];
    backgroundTasks.run(owner, () -> {
      char[] password = typed.length > 0 ? typed : vault.secretFor(connection.credentialRef());
      try {
        return connectionService.testConnection(connection, password);
      } finally {
        Arrays.fill(password, '\0');
      }
    }, result -> show(connection, result));
  }

  private void show(DatabaseConnection connection, ConnectionTestResult result) {
    list.recordTest(connection.id(), result);
    if (form.draft().map(draft -> draft.id().equals(connection.id())).orElse(false)) {
      form.showTestResult(result);
    }
    if (result.success()) {
      notices.notify("connections.test.success", NotificationVariant.SUCCESS);
    } else {
      notices.error(result.errorCodeOptional().orElse(ErrorCode.UNEXPECTED_ENGINE_ERROR));
    }
  }
}
