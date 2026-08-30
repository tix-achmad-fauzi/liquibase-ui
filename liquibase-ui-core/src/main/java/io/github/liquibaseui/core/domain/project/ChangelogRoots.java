package io.github.liquibaseui.core.domain.project;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

public record ChangelogRoots(Path ddlRoot, Path dmlRoot) {

  public ChangelogRoots {
    Objects.requireNonNull(ddlRoot, "ddl changelog root is required");
  }

  public Optional<Path> dmlRootOptional() {
    return Optional.ofNullable(dmlRoot);
  }
}
