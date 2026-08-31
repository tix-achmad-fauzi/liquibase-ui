package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.service.StartupStateService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.service.ProjectService;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LiquibasePropertiesImportControllerTest {

  @TempDir
  Path tempDir;

  @Test
  void firstLaunchImport_whenApplied_updatesProjectStateAndStartupRoute() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    StartupStateService startupStateService = new StartupStateService(new NoopArtifactRegistry(), tempDir);
    ResourceBundle messages = ResourceBundle.getBundle("i18n.messages", Locale.ENGLISH);
    ProjectRepository repository = new NoopProjectRepository();
    FirstLaunchController controller = new FirstLaunchController(
        new ProjectService(repository),
        repository,
        viewModel,
        startupStateService,
        messages
    );

    controller.applyImportedProject(sampleImportResult(tempDir.resolve("workspace")));

    assertEquals("Imported project", viewModel.projectNameProperty().get());
    assertTrue(viewModel.statusProperty().get().contains("Imported liquibase.properties"));
    assertTrue(startupStateService.projectOpenProperty().get());
  }

  @Test
  void connectionsImport_whenApplied_updatesProjectAndSelectedConnection() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    ResourceBundle messages = ResourceBundle.getBundle("i18n.messages", Locale.ENGLISH);
    ProjectRepository repository = new NoopProjectRepository();
    ConnectionsViewController controller = new ConnectionsViewController(viewModel, repository, messages);

    controller.applyImportedProject(sampleImportResult(tempDir.resolve("workspace")));

    assertEquals("Imported project", viewModel.projectNameProperty().get());
    assertEquals("orders-dev-imported", viewModel.selectedConnectionProperty().get());
  }

  private static ProjectRepository.ImportResult sampleImportResult(Path rootPath) {
    Environment environment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase logicalDatabase = new LogicalDatabase(
        LogicalDatabaseId.random(),
        "orders",
        new ChangelogRoots(Path.of("db/orders/ddl/changelog.yaml"), null)
    );
    DatabaseConnection connection = new DatabaseConnection(
        ConnectionId.random(),
        "orders-dev-imported",
        environment.id(),
        logicalDatabase.id(),
        EngineType.POSTGRESQL,
        new ConnectionEndpoint("localhost", 5432, "orders", "jdbc:postgresql://localhost:5432/orders"),
        "orders_app",
        CredentialId.random(),
        new ArtifactId("imported-postgresql", "org.postgresql:postgresql:42.7.3")
    );
    Project project = new Project(
        ProjectId.random(),
        "Imported project",
        1,
        rootPath,
        List.of(environment),
        List.of(logicalDatabase),
        List.of(connection)
    );
    return new ProjectRepository.ImportResult(project, List.of("logLevel"), List.of("password"));
  }

  private static final class NoopArtifactRegistry implements ArtifactRegistry {
    @Override
    public RegistrySnapshot scan(Path driverDir, Path extensionDir) {
      return new RegistrySnapshot(List.of(), List.of());
    }

    @Override
    public Optional<ArtifactDescriptor> findById(ArtifactId id) {
      return Optional.empty();
    }

    @Override
    public ArtifactRuntime acquireRuntime(ArtifactId id) {
      throw new UnsupportedOperationException();
    }
  }

  private static final class NoopProjectRepository implements ProjectRepository {
    @Override
    public Optional<Project> load(Path rootPath) {
      return Optional.empty();
    }

    @Override
    public Project initialize(Path rootPath, String projectName) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Project save(Project project) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Path> recentProjects() {
      return List.of();
    }

    @Override
    public ImportResult importLiquibaseProperties(Path rootPath, Path propertiesPath) {
      throw new UnsupportedOperationException();
    }
  }
}
