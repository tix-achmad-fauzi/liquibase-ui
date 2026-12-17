package io.github.liquibaseui.engine.liquibase.changelog;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * One rule for changelog locations, shared by inspection and execution so changeset keys agree:
 * a changelog is a file inside the project root, named to Liquibase relative to that root with
 * forward slashes (as the tracking table records it).
 */
public final class ChangelogPaths {

  private ChangelogPaths() {
  }

  /**
   * @return {@code changelogFile} relative to {@code projectRoot}, forward-slashed
   * @throws CoreException {@code PATH_OUTSIDE_ROOT} when absolute or leaving the root;
   *     {@code CHANGELOG_INVALID} when the file does not exist
   */
  public static String relativeInside(Path projectRoot, Path changelogFile) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(changelogFile, "changelogFile is required");
    if (changelogFile.isAbsolute()) {
      throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Changelog path must be relative to the project root");
    }
    Path root = projectRoot.toAbsolutePath().normalize();
    Path resolved = root.resolve(changelogFile).normalize();
    if (!resolved.startsWith(root)) {
      throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Changelog path leaves the project root: " + changelogFile);
    }
    if (!Files.isRegularFile(resolved)) {
      throw new CoreException(ErrorCode.CHANGELOG_INVALID, "Changelog file not found: " + changelogFile);
    }
    return root.relativize(resolved).toString().replace('\\', '/');
  }
}
