package io.github.liquibaseui.app.view.changelogs;

import io.github.liquibaseui.app.service.ChangesetDeletionService;
import io.github.liquibaseui.app.service.ChangesetDeletionService.StreamDeletability;
import io.github.liquibaseui.app.view.changelogs.ChangelogStream.Kind;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Reads what may be deleted in each stream, apart from {@link ChangelogsLoader} so the changeset
 * lists never wait for a database. Blocking: it is called from a {@code BackgroundTasks} lambda.
 */
final class DeletabilityLoader {

  private final ChangesetDeletionService deletionService;

  DeletabilityLoader(ChangesetDeletionService deletionService) {
    this.deletionService = Objects.requireNonNull(deletionService, "deletionService is required");
  }

  /** A stream the logical database does not have is missing from the result. */
  Map<Kind, StreamDeletability> load(Path root, Project project, LogicalDatabase logicalDatabase) {
    Map<Kind, StreamDeletability> result = new EnumMap<>(Kind.class);
    deletionService.deletability(root, project, logicalDatabase)
        .forEach((stream, deletability) -> result.put(Kind.valueOf(stream.name()), deletability));
    return result;
  }
}
