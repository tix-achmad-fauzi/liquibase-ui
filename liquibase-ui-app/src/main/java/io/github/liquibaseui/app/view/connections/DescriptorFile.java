package io.github.liquibaseui.app.view.connections;

import io.github.liquibaseui.app.ui.WorkspaceFolderPicker;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.service.ProjectService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads and writes the open project's {@code liquibase-ui.yaml} for the Connections screen
 * (docs/v7/TECH.md §7.1). Two sessions may edit the same project: before writing, the descriptor's
 * modification time is compared with the one this screen loaded. On a mismatch nothing is written
 * and the current descriptor is returned, so the screen reloads instead of overwriting silently.
 *
 * <p>All methods block on file I/O and are called from {@code BackgroundTasks} lambdas. Import goes
 * through the core {@link ProjectRepository} port because {@link ProjectService} has no import use
 * case (as on First launch).
 */
final class DescriptorFile {

  static final String PROPERTIES_FILE = "liquibase.properties";

  /** Serializes check-then-write across sessions (single server node). */
  private static final Object WRITE_LOCK = new Object();

  private final ProjectService projectService;
  private final ProjectRepository projectRepository;

  DescriptorFile(ProjectService projectService, ProjectRepository projectRepository) {
    this.projectService = Objects.requireNonNull(projectService, "projectService is required");
    this.projectRepository = Objects.requireNonNull(projectRepository, "projectRepository is required");
  }

  /** A descriptor snapshot and the modification time it was read at. */
  record Loaded(Project project, FileTime modified) {
  }

  /** Result of {@link #save}: written, or refused because another session changed the file. */
  record SaveOutcome(Loaded loaded, boolean conflict) {
  }

  /** Result of {@link #importProperties}: the merged project and the keys that were not imported. */
  record Imported(Loaded loaded, int secretKeys, int unsupportedKeys) {
  }

  Loaded load(Path root) {
    synchronized (WRITE_LOCK) {
      FileTime modified = modified(root);
      Project project = projectService.open(root)
          .orElseThrow(() -> new CoreException(ErrorCode.VALIDATION_FAILED, "project descriptor is missing"));
      return new Loaded(project, modified);
    }
  }

  /**
   * Writes {@code project} unless the descriptor changed since {@code expected}. {@code beforeWrite}
   * runs after the check and before the write (the vault entry for a new password), so nothing is
   * stored when the save is refused.
   */
  SaveOutcome save(Project project, FileTime expected, Runnable beforeWrite) {
    Objects.requireNonNull(project, "project is required");
    Path root = project.rootPath();
    synchronized (WRITE_LOCK) {
      FileTime current = modified(root);
      if (!current.equals(expected)) {
        return new SaveOutcome(load(root), true);
      }
      beforeWrite.run();
      Project saved = projectService.save(project);
      return new SaveOutcome(new Loaded(saved, modified(root)), false);
    }
  }

  /**
   * Merges {@code liquibase.properties} from the project folder into the descriptor (a new
   * connection; secrets are skipped by the importer). Empty when the folder has none; a file linking
   * out of the project is refused with {@code PATH_OUTSIDE_ROOT}.
   */
  Optional<Imported> importProperties(Path root) {
    Path properties = WorkspaceFolderPicker.requireInside(root, root.resolve(PROPERTIES_FILE));
    if (!Files.isRegularFile(properties)) {
      return Optional.empty();
    }
    synchronized (WRITE_LOCK) {
      ProjectRepository.ImportResult result = projectRepository.importLiquibaseProperties(root, properties);
      return Optional.of(new Imported(
          new Loaded(result.project(), modified(root)),
          result.skippedSecretKeys().size(),
          result.unsupportedKeys().size()));
    }
  }

  private static FileTime modified(Path root) {
    try {
      return Files.getLastModifiedTime(root.resolve(WorkspaceFolderPicker.DESCRIPTOR_NAME));
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
