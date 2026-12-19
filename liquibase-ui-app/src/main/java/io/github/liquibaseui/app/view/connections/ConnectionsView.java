package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.config.LiquibaseUiProperties;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.ConnectionService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.ProjectService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Connections (mockup 6, FR-V7-08): master-detail of the open project's connections, plus its
 * environments and logical databases ({@link ProjectSetupSection}). Everyone can read and test
 * connections; only ADMINs create or edit them, enter credentials (straight into the vault, AC7) and
 * import {@code liquibase.properties} (AC6). Every ADMIN action re-checks the role server-side.
 *
 * <p>The descriptor is re-read on each visit and written through {@link DescriptorFile}, which
 * refuses a save when another session changed the file meanwhile and reloads instead (TECH §7.1).
 * File, vault and database work runs through {@link BackgroundTasks}.
 */
@Route(value = "connections", layout = MainLayout.class)
@PermitAll
public class ConnectionsView extends VerticalLayout implements HasDynamicTitle {

  private static final EngineType DEFAULT_ENGINE = EngineType.POSTGRESQL;

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final AuthenticationContext authenticationContext;
  private final EnvironmentService environmentService;
  private final ProjectService projectService;
  private final ConnectionService connectionService;
  private final ArtifactRegistry artifactRegistry;
  private final Path dataDirectory;
  private final DescriptorFile descriptorFile;
  private final ConnectionWriter writer;
  private final boolean editable;
  private final ConnectionList list = new ConnectionList(this::onSelect);
  private final Notices notices = new Notices(this);
  private final ConnectionForm form;
  private final ProjectSetupSection setup;
  private ConnectionTestRunner tester;
  private Project project;
  private ArtifactChoices choices = ArtifactChoices.NONE;

  public ConnectionsView(
      ProjectService projectService,
      ProjectRepository projectRepository,
      EnvironmentService environmentService,
      ConnectionService connectionService,
      SecretStore secretStore,
      ArtifactRegistry artifactRegistry,
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      AuthenticationContext authenticationContext,
      LiquibaseUiProperties properties
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.authenticationContext = authenticationContext;
    this.environmentService = environmentService;
    this.projectService = projectService;
    this.connectionService = connectionService;
    this.artifactRegistry = artifactRegistry;
    this.dataDirectory = properties.dataDir();
    this.descriptorFile = new DescriptorFile(projectService, projectRepository);
    CredentialVault vault = new CredentialVault(secretStore);
    this.editable = isAdmin();
    this.writer = new ConnectionWriter(this, backgroundTasks, descriptorFile, vault, notices, this::isAdmin,
        this::apply);
    this.form = new ConnectionForm(editable, () -> this.tester.run(), this::save);
    this.tester = new ConnectionTestRunner(this, editable, form, list, vault, connectionService,
        backgroundTasks, notices);
    this.setup = new ProjectSetupSection(editable, environmentService, () -> project,
        (updated, beforeWrite) -> {
          if (writer.requireAdmin()) {
            writer.write(updated, beforeWrite, () -> notices.notify("connections.saved", NotificationVariant.SUCCESS));
          }
        },
        exception -> notices.error(exception.getCode()));
    setId("screen-connections");
    addClassNames("lbui-page", "lbui-page--wide");
    setPadding(false);

    Div masterDetail = new Div(list, form);
    masterDetail.addClassName("lbui-master-detail");
    if (editable) {
      Button newConnection = new Button(getTranslation("connections.new"), event -> newConnection());
      newConnection.setId("connection-new");
      newConnection.addThemeVariants(ButtonVariant.AURA_PRIMARY);
      Button importProperties = new Button(getTranslation("connections.import"), event -> writer.importProperties(project.rootPath()));
      importProperties.setId("connection-import");
      add(new HorizontalLayout(newConnection, importProperties));
    }
    add(masterDetail, setup);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("connections").labelKey()));
  }

  /** Re-reads the descriptor (and, for ADMINs, the driver folders) on every visit. */
  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    projectSession.root().ifPresent(root -> backgroundTasks.run(this, () -> new Reloaded(
            descriptorFile.load(root),
            editable ? ArtifactChoices.scan(artifactRegistry, dataDirectory) : ArtifactChoices.NONE),
        reloaded -> {
          choices = reloaded.choices();
          apply(reloaded.loaded());
        }));
  }

  private record Reloaded(DescriptorFile.Loaded loaded, ArtifactChoices choices) {
  }

  private void apply(DescriptorFile.Loaded loaded) {
    writer.loaded(loaded.modified());
    projectSession.update(loaded.project());
    project = projectSession.project().orElse(loaded.project());
    List<Environment> byRank = environmentService.orderedByRank(project);
    list.show(project.connections(), byRank);
    form.setChoices(project, byRank, choices);
    setup.show(byRank, project.logicalDatabases());
    form.draft().filter(ConnectionDraft::persisted)
        .filter(draft -> project.connections().stream().anyMatch(connection -> connection.id().equals(draft.id())))
        .ifPresentOrElse(draft -> list.select(draft.id()), form::hide);
  }

  private void onSelect(Optional<DatabaseConnection> selected) {
    selected.ifPresent(connection -> {
      form.edit(ConnectionDraft.of(connection));
      projectSession.selectConnection(connection.id());
    });
  }

  private void newConnection() {
    if (!writer.requireAdmin()) {
      return;
    }
    try {
      projectService.assertConnectionCanBeAdded(project);
    } catch (CoreException exception) {
      notices.error(exception.getCode());
      return;
    }
    Optional<LogicalDatabase> logicalDatabase = projectSession.selectedLogicalDatabase()
        .or(() -> project.logicalDatabases().stream().findFirst());
    if (logicalDatabase.isEmpty()) {
      notices.notify("connections.needsLogicalDatabase", NotificationVariant.WARNING);
      return;
    }
    Environment first = environmentService.orderedByRank(project).getFirst();
    list.deselect();
    form.edit(ConnectionDraft.blank(first.id(), logicalDatabase.get().id(), DEFAULT_ENGINE));
  }

  private void save() {
    writer.save(project, form, list);
  }

  private boolean isAdmin() {
    return authenticationContext.hasRole(Role.ADMIN.name());
  }
}
