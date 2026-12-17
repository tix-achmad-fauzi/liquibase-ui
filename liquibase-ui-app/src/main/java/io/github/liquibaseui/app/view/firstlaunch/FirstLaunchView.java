package io.github.liquibaseui.app.view.firstlaunch;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.config.LiquibaseUiProperties;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.service.StartupStateService;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.WorkspaceFolderPicker;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.service.ProjectService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * First launch (mockup 10, FR-V7-07): the empty-state steps, opening or initializing a project
 * through the {@link WorkspaceFolderPicker}, recent projects, and the ADMIN-only actions
 * (create a new project from the template, import {@code liquibase.properties}, which adds a
 * connection, and driver rescan).
 *
 * <p>Every chosen path is confined to the workspace root server-side. Opening a project puts it in
 * this browser session's {@link ProjectSession} and navigates to Overview.
 */
@Route(value = "", layout = MainLayout.class)
@PermitAll
public class FirstLaunchView extends VerticalLayout implements HasDynamicTitle, BeforeEnterObserver {

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final StartupStateService startupStateService;
  private final AuthenticationContext authenticationContext;
  private final ProjectOpening opening;
  private final FirstLaunchSteps steps = new FirstLaunchSteps();
  private final Div importReportSlot = new Div();
  private final Div recentSlot = new Div();

  public FirstLaunchView(
      ProjectService projectService,
      ProjectRepository projectRepository,
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      StartupStateService startupStateService,
      AuthenticationContext authenticationContext,
      LiquibaseUiProperties properties
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.startupStateService = startupStateService;
    this.authenticationContext = authenticationContext;
    this.opening = new ProjectOpening(projectService, projectRepository, properties.workspaceRoot());
    setId("screen-first-launch");
    addClassName("lbui-first-launch-screen");
    addClassName("lbui-page");
    setPadding(false);
    setAlignItems(Alignment.CENTER);
    importReportSlot.setId("import-report-slot");
    Span footnote = new Span(getTranslation("firstlaunch.footnote"));
    footnote.addClassNames("lbui-text-tertiary", "lbui-first-launch-footnote");
    add(steps, actions(), importReportSlot, recentSlot, footnote);
  }

  /** Re-reads the recent projects on every visit; Vaadin reuses this instance for the root route. */
  @Override
  public void beforeEnter(BeforeEnterEvent event) {
    recentSlot.removeAll();
    recentSlot.add(new RecentProjectsList(opening.recentProjects(), opening::displayPath, this::open));
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("first-launch").labelKey()));
  }

  private Div actions() {
    Button openProject = new Button(getTranslation("firstlaunch.openProject"), event -> pickFolder(this::open));
    openProject.setId("open-project");
    openProject.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    Div actions = new Div(openProject);
    actions.addClassName("lbui-first-launch-actions");
    if (isAdmin()) {
      Button newProject = new Button(getTranslation("firstlaunch.newProject"), event -> openNewProjectDialog());
      newProject.setId("new-project");
      Button importProperties = new Button(getTranslation("firstlaunch.importProperties"),
          event -> pickFolder(this::importProperties));
      importProperties.setId("import-properties");
      Button rescan = new Button(getTranslation("firstlaunch.rescanDrivers"), event -> rescanDrivers());
      rescan.setId("rescan-drivers");
      actions.add(newProject, importProperties, rescan);
    }
    return actions;
  }

  private void pickFolder(Consumer<Path> onSelected) {
    new WorkspaceFolderPicker(opening.workspaceRoot(), onSelected).open();
  }

  /** Opens the project at {@code folder}, offering to initialize it when it has no descriptor. */
  void open(Path folder) {
    backgroundTasks.run(this, () -> opening.load(folder), loaded -> loaded.ifPresentOrElse(
        project -> enter(project, folder),
        () -> confirmInitialize(folder)));
  }

  private void confirmInitialize(Path folder) {
    ConfirmDialog dialog = new ConfirmDialog();
    dialog.setId("initialize-project-dialog");
    dialog.setHeader(getTranslation("firstlaunch.initialize.header"));
    dialog.setText(getTranslation("firstlaunch.initialize.text", opening.displayPath(folder)));
    dialog.setConfirmText(getTranslation("firstlaunch.initialize.confirm"));
    dialog.setCancelable(true);
    dialog.setCancelText(getTranslation("firstlaunch.initialize.cancel"));
    dialog.addConfirmListener(event ->
        backgroundTasks.run(this, () -> opening.initialize(folder), project -> enter(project, folder)));
    dialog.open();
  }

  private void openNewProjectDialog() {
    if (!requireAdmin()) {
      return;
    }
    NewProjectDialog[] dialog = new NewProjectDialog[1];
    dialog[0] = new NewProjectDialog(authenticationContext.getPrincipalName().orElse(""),
        scaffold -> createProject(dialog[0], scaffold));
    dialog[0].open();
  }

  /**
   * Scaffolds the project (ADMIN only, re-checked here) and opens it. A {@link CoreException} keeps
   * the dialog open: the two project codes show under the name field, any other code as a
   * notification.
   */
  void createProject(NewProjectDialog dialog, ProjectScaffold scaffold) {
    if (!requireAdmin()) {
      return;
    }
    backgroundTasks.run(this, () -> scaffoldOutcome(scaffold), outcome -> {
      if (outcome.failure() == null) {
        dialog.close();
        enter(outcome.project(), outcome.project().rootPath());
        return;
      }
      ErrorCode code = outcome.failure().getCode();
      String message = getTranslation("error." + code.name());
      if (code == ErrorCode.PROJECT_NAME_INVALID || code == ErrorCode.PROJECT_ALREADY_EXISTS) {
        dialog.showNameError(message);
      } else {
        Notification failed = new Notification(message, FirstLaunchSteps.NOTIFICATION_DURATION_MS);
        failed.addThemeVariants(NotificationVariant.ERROR);
        failed.open();
      }
    });
  }

  /** Captures a typed failure as a value, so the dialog can show it instead of a generic toast. */
  private ScaffoldOutcome scaffoldOutcome(ProjectScaffold scaffold) {
    try {
      return new ScaffoldOutcome(opening.scaffold(scaffold), null);
    } catch (CoreException failure) {
      return new ScaffoldOutcome(null, failure);
    }
  }

  private record ScaffoldOutcome(Project project, CoreException failure) {

  }

  private void importProperties(Path folder) {
    if (!requireAdmin()) {
      return;
    }
    backgroundTasks.run(this, () -> opening.importProperties(folder), result -> result.ifPresentOrElse(
        imported -> {
          projectSession.open(imported.project(), folder);
          importReportSlot.removeAll();
          importReportSlot.add(new ImportReport(imported, this::goToOverview));
        },
        () -> notify("firstlaunch.import.missing", NotificationVariant.WARNING)));
  }

  private void rescanDrivers() {
    if (!requireAdmin()) {
      return;
    }
    backgroundTasks.run(this, () -> {
      startupStateService.refreshDrivers();
      return startupStateService.hasDriversAvailable();
    }, steps::showDriverScan);
  }

  private void enter(Project project, Path folder) {
    projectSession.open(project, folder);
    goToOverview();
  }

  private void goToOverview() {
    getUI().ifPresent(ui -> ui.navigate(NavigationRegistry.byId("overview").viewClass()));
  }

  private boolean isAdmin() {
    return authenticationContext.hasRole(Role.ADMIN.name());
  }

  /** Server-side role check (hidden buttons are not a security boundary); false = denied. */
  private boolean requireAdmin() {
    if (isAdmin()) {
      return true;
    }
    Notification denied = new Notification(
        getTranslation("error." + ErrorCode.ACCESS_DENIED.name()), FirstLaunchSteps.NOTIFICATION_DURATION_MS);
    denied.addThemeVariants(NotificationVariant.ERROR);
    denied.open();
    return false;
  }

  private void notify(String key, NotificationVariant variant) {
    Notification notification = new Notification(getTranslation(key), FirstLaunchSteps.NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(variant);
    notification.open();
  }
}
