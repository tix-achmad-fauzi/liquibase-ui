package io.github.liquibaseui.app.service;

import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * The changelog stream a new changeset is authored into: the DDL or the DML master of a logical
 * database (docs/v11/PLAN.md). The master path is the one stored in the project's
 * {@code ChangelogRoots}; relative paths are relative to the project root.
 */
public enum ChangelogStream {
  DDL,
  DML;

  /** The master changelog of this stream, absent when the logical database has none (DML only). */
  public Optional<Path> master(LogicalDatabase logicalDatabase) {
    Objects.requireNonNull(logicalDatabase, "logicalDatabase is required");
    return this == DDL
        ? Optional.of(logicalDatabase.changelogs().ddlRoot())
        : logicalDatabase.changelogs().dmlRootOptional();
  }

  /** Whether the logical database has a master for this stream. */
  public boolean isAvailable(LogicalDatabase logicalDatabase) {
    return master(logicalDatabase).isPresent();
  }

  /**
   * @throws CoreException {@code CHANGELOG_STREAM_UNAVAILABLE} when the logical database has no master
   *     for this stream
   */
  public Path requireMaster(LogicalDatabase logicalDatabase) {
    return master(logicalDatabase).orElseThrow(() -> new CoreException(ErrorCode.CHANGELOG_STREAM_UNAVAILABLE,
        "The logical database has no " + name() + " changelog"));
  }
}
