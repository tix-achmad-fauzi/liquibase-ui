package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.nio.file.Path;
import java.util.List;

public interface ChangelogInspector {

  ValidationResult validate(ConnectionId connectionId, Path changelogRoot);

  List<NormalizedChangeset> inspect(ConnectionId connectionId, Path changelogRoot);

  record ValidationResult(boolean valid, String message) {
  }
}
