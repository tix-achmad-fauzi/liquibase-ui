package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ChangelogInspector;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

public class ChangelogService {

  private final ChangelogInspector changelogInspector;

  public ChangelogService(ChangelogInspector changelogInspector) {
    this.changelogInspector = Objects.requireNonNull(changelogInspector, "changelogInspector is required");
  }

  public ChangelogInspector.ValidationResult validate(ConnectionId connectionId, Path projectRoot, Path changelogFile) {
    return changelogInspector.validate(connectionId, projectRoot, changelogFile);
  }

  public List<NormalizedChangeset> list(ConnectionId connectionId, Path projectRoot, Path changelogFile) {
    return changelogInspector.inspect(connectionId, projectRoot, changelogFile);
  }
}
