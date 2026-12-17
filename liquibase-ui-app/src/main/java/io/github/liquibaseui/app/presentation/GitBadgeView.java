package io.github.liquibaseui.app.presentation;

import io.github.liquibaseui.core.port.GitStatusPort;
import java.util.Objects;

/** Branch and uncommitted-change badges for the sidebar project card. */
public record GitBadgeView(String branch, int uncommittedCount) {

  public GitBadgeView {
    branch = Texts.nullToEmpty(branch).trim();
    if (uncommittedCount < 0) {
      throw new IllegalArgumentException("uncommittedCount must be >= 0");
    }
  }

  public static GitBadgeView of(GitStatusPort.GitStatus status) {
    Objects.requireNonNull(status, "status is required");
    return new GitBadgeView(status.branch().orElse(""), status.uncommittedCount());
  }

  public static GitBadgeView none() {
    return new GitBadgeView("", 0);
  }

  public boolean branchVisible() {
    return !branch.isEmpty();
  }

  public boolean uncommittedVisible() {
    return uncommittedCount > 0;
  }
}
