package io.github.liquibaseui.app.view.firstlaunch;

import io.github.liquibaseui.app.ui.WorkspaceFolderPicker;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.service.ProjectService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * File-system side of First launch: open, initialize, import and recent projects, every path
 * confined to the workspace root (docs/v7/TECH.md §10). The blocking methods are called from
 * {@code BackgroundTasks} lambdas.
 *
 * <p>Import goes through the core {@link ProjectRepository} port because {@link ProjectService}
 * exposes no import use case; no store type is referenced here.
 */
final class ProjectOpening {

  static final String PROPERTIES_FILE = "liquibase.properties";

  private final ProjectService projectService;
  private final ProjectRepository projectRepository;
  private final Path workspaceRoot;

  ProjectOpening(ProjectService projectService, ProjectRepository projectRepository, Path workspaceRoot) {
    this.projectService = Objects.requireNonNull(projectService, "projectService is required");
    this.projectRepository = Objects.requireNonNull(projectRepository, "projectRepository is required");
    this.workspaceRoot = Objects.requireNonNull(workspaceRoot, "workspaceRoot is required");
  }

  Path workspaceRoot() {
    return workspaceRoot;
  }

  /** The project at {@code folder} (inside the workspace), or empty when it has no descriptor. */
  Optional<Project> load(Path folder) {
    return projectService.open(inside(folder));
  }

  /** Writes a new descriptor named after the folder. */
  Project initialize(Path folder) {
    Path root = inside(folder);
    return projectService.initialize(root, root.getFileName().toString());
  }

  /**
   * Creates {@code <workspace-root>/<name>/} from the scaffold (docs/v10/PLAN.md) and confines the
   * resulting real path to the workspace root. If it somehow escaped, the new folder is not opened.
   */
  Project scaffold(ProjectScaffold scaffold) {
    Project project = projectService.scaffold(workspaceRoot, scaffold);
    WorkspaceFolderPicker.requireInside(workspaceRoot, project.rootPath());
    return project;
  }

  /**
   * Imports {@code liquibase.properties} from the project folder itself. Empty when the folder has
   * none. A properties file that is a link out of the project is refused with
   * {@code PATH_OUTSIDE_ROOT}.
   */
  Optional<ProjectRepository.ImportResult> importProperties(Path folder) {
    Path root = inside(folder);
    Path properties = WorkspaceFolderPicker.requireInside(root, root.resolve(PROPERTIES_FILE));
    if (!Files.isRegularFile(properties)) {
      return Optional.empty();
    }
    return Optional.of(projectRepository.importLiquibaseProperties(root, properties));
  }

  /** Recent projects that still exist inside the workspace root, as real paths, newest first. */
  List<Path> recentProjects() {
    Set<Path> result = new LinkedHashSet<>();
    for (Path candidate : projectService.recentProjects()) {
      if (WorkspaceFolderPicker.isInside(workspaceRoot, candidate)) {
        Path real = WorkspaceFolderPicker.requireInside(workspaceRoot, candidate);
        if (Files.isDirectory(real) && Files.isRegularFile(real.resolve(WorkspaceFolderPicker.DESCRIPTOR_NAME))) {
          result.add(real);
        }
      }
    }
    return List.copyOf(result);
  }

  /** The folder relative to the workspace root, for display; never an absolute server path. */
  String displayPath(Path folder) {
    Path root = WorkspaceFolderPicker.requireInside(workspaceRoot, workspaceRoot);
    Path relative = root.relativize(folder);
    return relative.toString().isEmpty() ? "." : relative.toString().replace('\\', '/');
  }

  private Path inside(Path folder) {
    return WorkspaceFolderPicker.requireInside(workspaceRoot, folder);
  }
}
