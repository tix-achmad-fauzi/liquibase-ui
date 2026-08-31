package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.Project;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public interface ProjectRepository {

  Optional<Project> load(Path rootPath);

  Project initialize(Path rootPath, String projectName);

  Project save(Project project);

  List<Path> recentProjects();

  ImportResult importLiquibaseProperties(Path rootPath, Path propertiesPath);

  record ImportResult(Project project, List<String> unsupportedKeys, List<String> skippedSecretKeys) {
    public ImportResult {
      Objects.requireNonNull(project, "project is required");
      unsupportedKeys = List.copyOf(Objects.requireNonNull(unsupportedKeys, "unsupportedKeys are required"));
      skippedSecretKeys = List.copyOf(Objects.requireNonNull(skippedSecretKeys, "skippedSecretKeys are required"));
    }
  }
}
