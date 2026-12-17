package io.github.liquibaseui.app.view.changelogs;

import io.github.liquibaseui.app.view.changelogs.ChangelogStream.Kind;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ChangelogInspector.ValidationResult;
import io.github.liquibaseui.core.service.ChangelogService;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads both changelog streams of a logical database for the Changelogs screen (FR-V7-09, AC12).
 * Blocking: it is called from a {@code BackgroundTasks} lambda. Parsing reads project files only, no
 * database.
 *
 * <p>Each stream is validated first and listed only when valid. A missing file or a path outside
 * the project keeps its typed code; any other invalid changelog becomes {@code CHANGELOG_INVALID}.
 * The parser's own message can name server paths, so it goes to the server log, never to the page.
 */
final class ChangelogsLoader {

  /** Parsing does not touch a database; the inspector port still takes a connection id. */
  private static final ConnectionId NO_CONNECTION = new ConnectionId(new UUID(0, 0));
  private static final Logger LOG = LoggerFactory.getLogger(ChangelogsLoader.class);

  private final ChangelogService changelogService;

  ChangelogsLoader(ChangelogService changelogService) {
    this.changelogService = Objects.requireNonNull(changelogService, "changelogService is required");
  }

  /** The DDL stream, then the DML stream (absent when the logical database has none). */
  List<ChangelogStream> load(Path root, LogicalDatabase logicalDatabase) {
    ChangelogStream ddl = read(Kind.DDL, root, logicalDatabase.changelogs().ddlRoot());
    ChangelogStream dml = logicalDatabase.changelogs().dmlRootOptional()
        .map(changelog -> read(Kind.DML, root, changelog))
        .orElseGet(() -> ChangelogStream.absent(Kind.DML));
    return List.of(ddl, dml);
  }

  private ChangelogStream read(Kind kind, Path root, Path changelog) {
    try {
      ValidationResult validation = changelogService.validate(NO_CONNECTION, root, changelog);
      if (!validation.valid()) {
        LOG.warn("Changelogs: {} changelog {} is invalid: {}", kind, changelog, validation.message());
        return ChangelogStream.failed(kind, changelog, ErrorCode.CHANGELOG_INVALID);
      }
      List<NormalizedChangeset> changesets = changelogService.list(NO_CONNECTION, root, changelog);
      return ChangelogStream.valid(kind, changelog, changesets);
    } catch (CoreException exception) {
      LOG.warn("Changelogs: {} changelog {} unreadable ({})", kind, changelog, exception.getCode());
      return ChangelogStream.failed(kind, changelog, exception.getCode());
    } catch (RuntimeException exception) {
      LOG.warn("Changelogs: {} changelog {} unreadable", kind, changelog, exception);
      return ChangelogStream.failed(kind, changelog, ErrorCode.CHANGELOG_INVALID);
    }
  }
}
