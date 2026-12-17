package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.nio.file.Path;
import java.util.List;

public interface ChangelogInspector {

  /**
   * @param projectRoot the project folder; changeset keys are relative to it, as Liquibase records
   *     them in the tracking table
   * @param changelogFile the root changelog, relative to {@code projectRoot} (as in
   *     {@code ChangelogRoots}); a path leaving the project fails with {@code PATH_OUTSIDE_ROOT}
   */
  ValidationResult validate(ConnectionId connectionId, Path projectRoot, Path changelogFile);

  /** Changesets in changelog order, keyed project-root-relative (see {@link #validate}). */
  List<NormalizedChangeset> inspect(ConnectionId connectionId, Path projectRoot, Path changelogFile);

  record ValidationResult(boolean valid, String message) {
  }
}
