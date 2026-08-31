package io.github.liquibaseui.core.port;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public interface GitStatusPort {

  Optional<String> currentBranch(Path projectRoot);

  int uncommittedCount(Path projectRoot, List<Path> scopedPaths);

  boolean isDirty(Path projectRoot, List<Path> scopedPaths);

  default GitStatus status(Path projectRoot, List<Path> scopedPaths) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(scopedPaths, "scopedPaths are required");
    int count = uncommittedCount(projectRoot, scopedPaths);
    return new GitStatus(currentBranch(projectRoot), count, count > 0 || isDirty(projectRoot, scopedPaths));
  }

  record GitStatus(Optional<String> branch, int uncommittedCount, boolean dirty) {

    public GitStatus {
      branch = branch == null ? Optional.empty() : branch;
      if (uncommittedCount < 0) {
        throw new IllegalArgumentException("uncommittedCount must be >= 0");
      }
    }
  }
}
