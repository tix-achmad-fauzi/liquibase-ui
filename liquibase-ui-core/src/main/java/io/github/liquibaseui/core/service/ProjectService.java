package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.port.ProjectScaffolder;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ProjectService {

  private final ProjectRepository projectRepository;
  private final EnvironmentService environmentService;
  private final ProjectScaffolder projectScaffolder;

  public ProjectService(ProjectRepository projectRepository) {
    this(projectRepository, new EnvironmentService());
  }

  public ProjectService(ProjectRepository projectRepository, EnvironmentService environmentService) {
    this(projectRepository, environmentService, null);
  }

  /**
   * @param projectScaffolder port used by {@link #scaffold}; may be {@code null} when new-project
   *                          scaffolding is not wired (then {@link #scaffold} fails fast)
   */
  public ProjectService(
      ProjectRepository projectRepository,
      EnvironmentService environmentService,
      ProjectScaffolder projectScaffolder
  ) {
    this.projectRepository = Objects.requireNonNull(projectRepository, "projectRepository is required");
    this.environmentService = Objects.requireNonNull(environmentService, "environmentService is required");
    this.projectScaffolder = projectScaffolder;
  }

  public Optional<Project> open(Path rootPath) {
    return projectRepository.load(rootPath);
  }

  public Project openOrInitialize(Path rootPath, String projectName) {
    return projectRepository.load(rootPath)
        .orElseGet(() -> projectRepository.initialize(rootPath, projectName));
  }

  public Project initialize(Path rootPath, String projectName) {
    return projectRepository.initialize(rootPath, projectName);
  }

  public Project save(Project project) {
    return projectRepository.save(project);
  }

  /**
   * Creates {@code <workspaceRoot>/<name>/} with the skeleton of the scaffold and its descriptor
   * (docs/v10/PLAN.md): environment {@code dev} (rank 1, not protected) and one logical database
   * whose DDL and DML roots are the relative master files. The skeleton is written first; if saving
   * the descriptor fails, the new folder is discarded and the failure is rethrown.
   */
  public Project scaffold(Path workspaceRoot, ProjectScaffold scaffold) {
    Objects.requireNonNull(workspaceRoot, "workspaceRoot is required");
    Objects.requireNonNull(scaffold, "scaffold is required");
    if (projectScaffolder == null) {
      throw new IllegalStateException("ProjectScaffolder is not configured");
    }

    Path projectRoot = projectScaffolder.writeSkeleton(workspaceRoot, scaffold);
    try {
      return projectRepository.save(new Project(
          ProjectId.random(),
          scaffold.directoryName(),
          1,
          projectRoot,
          List.of(new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false)),
          List.of(new LogicalDatabase(
              LogicalDatabaseId.random(),
              scaffold.logicalDatabase(),
              new ChangelogRoots(scaffold.ddlMaster(), scaffold.dmlMaster())
          )),
          List.of()
      ));
    } catch (RuntimeException failure) {
      try {
        projectScaffolder.discard(workspaceRoot, projectRoot);
      } catch (RuntimeException discardFailure) {
        failure.addSuppressed(discardFailure);
      }
      throw failure;
    }
  }

  public void assertConnectionCanBeAdded(Project project) {
    environmentService.assertConnectionCanBeAdded(project);
  }

  public List<Path> recentProjects() {
    return projectRepository.recentProjects();
  }
}
