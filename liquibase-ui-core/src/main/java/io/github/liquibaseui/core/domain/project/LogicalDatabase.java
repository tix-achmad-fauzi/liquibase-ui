package io.github.liquibaseui.core.domain.project;

import java.util.Objects;

public record LogicalDatabase(LogicalDatabaseId id, String name, ChangelogRoots changelogs) {

  public LogicalDatabase {
    Objects.requireNonNull(id, "logical database id is required");
    name = Environment.normalizedName(name);
    Objects.requireNonNull(changelogs, "changelog roots are required");
  }
}
