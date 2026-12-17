package io.github.liquibaseui.app.view.locks;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.view.locks.LockLoader.Row;
import io.github.liquibaseui.app.view.locks.LockLoader.Target;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.LockService;
import io.github.liquibaseui.core.service.OperationPlanner;
import jakarta.annotation.security.PermitAll;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * Locks (mockup 7, FR-V7-12, AC16): the Liquibase changelog lock of every connection of the selected
 * logical database, inspected on open and on Refresh (no polling). A held lock can be released after
 * confirmation, with the typed connection name on a protected environment. The release is a
 * {@code RELEASE_LOCK} plan run by {@link ExecutionService}: under the connection's operation lock,
 * through Liquibase's release-locks command (never SQL), and audited as the logged-in user. Every
 * role may release locks (FR-V7-03).
 */
@Route(value = "locks", layout = MainLayout.class)
@PermitAll
public class LocksView extends VerticalLayout implements HasDynamicTitle {

  static final int NOTIFICATION_DURATION_MS = 5000;
  static final String CONNECTION_COLUMN = "connection";
  static final String STATE_COLUMN = "state";
  static final String LOCKED_BY_COLUMN = "lockedBy";
  static final String GRANTED_COLUMN = "granted";
  static final String HELD_COLUMN = "held";
  static final String ACTION_COLUMN = "action";

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final EnvironmentService environmentService;
  private final OperationPlanner operationPlanner;
  private final ExecutionService executionService;
  private final ClockPort clockPort;
  private final LockLoader loader;
  private final Paragraph emptyState = new Paragraph();
  private final Paragraph summary = new Paragraph();
  private final Button refresh = new Button();
  private final LockTable table = new LockTable(row -> new ReleaseLockDialog(row, () -> release(row)).open());
  private Project project;
  private LogicalDatabase logicalDatabase;
  private Instant inspectedAt;
  private BackgroundTasks.Handle loading = BackgroundTasks.Handle.NONE;

  public LocksView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      LockService lockService,
      EnvironmentService environmentService,
      OperationPlanner operationPlanner,
      ExecutionService executionService,
      ClockPort clockPort
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.environmentService = environmentService;
    this.operationPlanner = operationPlanner;
    this.executionService = executionService;
    this.clockPort = clockPort;
    this.loader = new LockLoader(lockService);
    setId("screen-locks");
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    emptyState.setId("locks-empty");
    emptyState.setVisible(false);
    summary.setId("locks-summary");
    summary.addClassName("lbui-text-secondary");
    refresh.setId("locks-refresh");
    refresh.setText(getTranslation("locks.refresh"));
    refresh.setIcon(VaadinIcon.REFRESH.create());
    refresh.addClickListener(event -> reload());
    showContent(false);
    add(emptyState, summary, refresh, table);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("locks").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    project = projectSession.project().orElse(null);
    logicalDatabase = projectSession.selectedLogicalDatabase().orElse(null);
    if (project == null || logicalDatabase == null) {
      showEmpty(project == null ? null : "locks.noLogicalDatabase");
      return;
    }
    if (targets().isEmpty()) {
      showEmpty("locks.noConnections");
      return;
    }
    emptyState.setVisible(false);
    reload();
  }

  /** The logical database's connections in environment rank order, with their protection. */
  private List<Target> targets() {
    List<Environment> ranked = environmentService.orderedByRank(project);
    return project.connections().stream()
        .filter(connection -> connection.logicalDatabaseId().equals(logicalDatabase.id()))
        .sorted(Comparator.comparingInt(connection -> rankIndex(ranked, connection)))
        .map(connection -> new Target(connection, protectedEnvironment(ranked, connection)))
        .toList();
  }

  private static int rankIndex(List<Environment> ranked, DatabaseConnection connection) {
    for (int index = 0; index < ranked.size(); index++) {
      if (ranked.get(index).id().equals(connection.environmentId())) {
        return index;
      }
    }
    return Integer.MAX_VALUE;
  }

  private static boolean protectedEnvironment(List<Environment> environments, DatabaseConnection connection) {
    return environments.stream()
        .filter(environment -> environment.id().equals(connection.environmentId()))
        .findFirst()
        .map(Environment::protectedEnvironment)
        .orElse(false);
  }

  private void reload() {
    if (project == null || logicalDatabase == null) {
      return;
    }
    List<Target> targets = targets();
    refresh.setEnabled(false);
    loading.cancel();
    loading = backgroundTasks.run(this, () -> loader.load(targets), rows -> {
      inspectedAt = clockPort.now();
      table.show(rows, inspectedAt);
      long locked = rows.stream().filter(Row::locked).count();
      summary.setText(locked == 0 ? getTranslation("locks.summary.none")
          : getTranslation(locked == 1 ? "locks.summary.one" : "locks.summary.many", locked));
      refresh.setEnabled(true);
      showContent(true);
    }, () -> refresh.setEnabled(true));
  }

  /** Runs the confirmed release off the UI thread; typed errors arrive as notifications. */
  private void release(Row row) {
    DatabaseConnection connection = row.connection();
    boolean protectedEnvironment = row.protectedEnvironment();
    refresh.setEnabled(false);
    backgroundTasks.run(this, () -> {
      OperationPlan plan = operationPlanner.planReleaseLock(connection.id(), clockPort.now(), protectedEnvironment);
      return executionService.execute(plan, true, plan.fingerprint());
    }, result -> released(connection, result), this::reload);
  }

  private void released(DatabaseConnection connection, ExecutionResult result) {
    Notification notification = new Notification(getTranslation(
        result.success() ? "locks.released" : "locks.releaseFailed",
        connection.name(), result.operationId().value().toString()), NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(result.success() ? NotificationVariant.SUCCESS : NotificationVariant.ERROR);
    notification.open();
    reload();
  }

  private void showEmpty(String messageKey) {
    showContent(false);
    emptyState.setVisible(messageKey != null);
    if (messageKey != null) {
      emptyState.setText(getTranslation(messageKey));
    }
  }

  private void showContent(boolean visible) {
    summary.setVisible(visible);
    refresh.setVisible(visible);
    table.setVisible(visible);
  }
}
