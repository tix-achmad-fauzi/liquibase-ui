package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.port.ProjectRepository;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ProjectService {

  private final ProjectRepository projectRepository;
  private final EnvironmentService environmentService;

  public ProjectService(ProjectRepository projectRepository) {
    this(projectRepository, new EnvironmentService());
  }

  public ProjectService(ProjectRepository projectRepository, EnvironmentService environmentService) {
    this.projectRepository = Objects.requireNonNull(projectRepository, "projectRepository is required");
    this.environmentService = Objects.requireNonNull(environmentService, "environmentService is required");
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

  public void assertConnectionCanBeAdded(Project project) {
    environmentService.assertConnectionCanBeAdded(project);
  }

  public List<Path> recentProjects() {
    return projectRepository.recentProjects();
  }
}
