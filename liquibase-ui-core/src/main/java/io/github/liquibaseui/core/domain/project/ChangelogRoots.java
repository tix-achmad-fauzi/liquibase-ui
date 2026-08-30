package io.github.liquibaseui.core.domain.project;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

public record ChangelogRoots(Path ddlRoot, Path dmlRoot) {

  public static final String DDL_TRACKING_TABLE = "DATABASECHANGELOG";
  public static final String DDL_LOCK_TABLE = "DATABASECHANGELOGLOCK";
  public static final String DML_TRACKING_TABLE = "DATABASECHANGELOG_DML";
  public static final String DML_LOCK_TABLE = "DATABASECHANGELOGLOCK_DML";

  public ChangelogRoots {
    Objects.requireNonNull(ddlRoot, "ddl changelog root is required");
    if (dmlRoot != null && ddlRoot.normalize().equals(dmlRoot.normalize())) {
      throw new IllegalArgumentException("DML changelog root must be different from DDL changelog root");
    }
  }

  public Optional<Path> dmlRootOptional() {
    return Optional.ofNullable(dmlRoot);
  }
}
