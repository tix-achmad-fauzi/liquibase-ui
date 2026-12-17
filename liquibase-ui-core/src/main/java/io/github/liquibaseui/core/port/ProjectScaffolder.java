package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import java.nio.file.Path;

/** Writes the file skeleton of a new project (docs/v10/PLAN.md). Implemented in the store module. */
public interface ProjectScaffolder {

  /**
   * Creates {@code <workspaceRoot>/<directoryName>/} with the masters and example changesets of the
   * scaffold, all or nothing. The descriptor ({@code liquibase-ui.yaml}) is not written here.
   *
   * @return the real path of the new project root
   * @throws io.github.liquibaseui.core.error.CoreException {@code PROJECT_ALREADY_EXISTS} when the
   *     target exists; {@code PATH_OUTSIDE_ROOT} when it would leave the workspace root
   */
  Path writeSkeleton(Path workspaceRoot, ProjectScaffold scaffold);

  /** Removes a project root this scaffolder created, after a later step failed. Never leaves the workspace. */
  void discard(Path workspaceRoot, Path projectRoot);
}
