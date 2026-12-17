package io.github.liquibaseui.app.view.authoring;

import io.github.liquibaseui.app.service.ChangelogStream;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.AuthoringFormat;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import java.nio.file.Path;
import java.util.Locale;

/**
 * What step 1 shows about where a changeset goes (docs/v11/PLAN.md D2): the stream's
 * {@code changesets/} folder and the file name with the format's extension. Pure path arithmetic on
 * the descriptor's master path; it never touches the file system, so it is safe on the UI thread.
 * The service stays the authority on the real target.
 */
final class TargetPaths {

  private TargetPaths() {
  }

  /** The stream's folder relative to the project root, with a trailing slash. */
  static String folder(Path root, LogicalDatabase logicalDatabase, ChangelogStream stream) {
    Path master = logicalDatabase == null ? null : stream.master(logicalDatabase).orElse(null);
    if (master == null) {
      return "changesets/";
    }
    Path normalized = master.normalize();
    if (root != null && normalized.isAbsolute() && normalized.startsWith(root)) {
      normalized = root.relativize(normalized);
    }
    Path parent = normalized.getParent();
    String folder = parent == null ? "changesets" : parent.resolve("changesets").toString();
    return folder.replace('\\', '/') + "/";
  }

  /** {@code name} with the format's extension appended unless it already ends with one. */
  static String fileName(String name, AuthoringFormat format) {
    String lower = name.toLowerCase(Locale.ROOT);
    boolean hasExtension = switch (format) {
      case XML -> lower.endsWith(".xml");
      case YAML -> lower.endsWith(".yaml") || lower.endsWith(".yml");
    };
    return hasExtension ? name : name + format.extension();
  }
}
