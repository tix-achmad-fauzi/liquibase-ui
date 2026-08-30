package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.Project;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public interface ProjectRepository {

  Optional<Project> load(Path rootPath);

  Project initialize(Path rootPath, String projectName);

  Project save(Project project);

  List<Path> recentProjects();
}
