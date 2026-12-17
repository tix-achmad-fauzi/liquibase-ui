package io.github.liquibaseui.core.domain.project;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Request to scaffold a new project under the workspace root (docs/v10/PLAN.md). Pure domain: it
 * validates the four user inputs and exposes the relative file layout; it does no I/O.
 *
 * @param directoryName    directory and project name; {@code ^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$}
 * @param logicalDatabase  logical database name, same rule as {@link Environment} names (trimmed)
 * @param author           changeset author: trimmed, 1-64 characters, no line breaks, no colon
 * @param format           format of the masters and example changesets
 */
public record ProjectScaffold(String directoryName, String logicalDatabase, String author, ChangelogFormat format) {

  public static final int MAX_AUTHOR_LENGTH = 64;

  static final String DESCRIPTOR_FILE = "liquibase-ui.yaml";

  private static final Pattern DIRECTORY_NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$");
  private static final Pattern LINE_BREAK = Pattern.compile("[\\n\\r\\u0085\\u2028\\u2029]");

  public ProjectScaffold {
    Objects.requireNonNull(directoryName, "directoryName is required");
    Objects.requireNonNull(logicalDatabase, "logicalDatabase is required");
    Objects.requireNonNull(author, "author is required");
    Objects.requireNonNull(format, "format is required");
    if (!DIRECTORY_NAME.matcher(directoryName).matches()) {
      throw new CoreException(ErrorCode.PROJECT_NAME_INVALID,
          "Project directory name must match " + DIRECTORY_NAME.pattern());
    }
    logicalDatabase = normalizedLogicalDatabase(logicalDatabase);
    author = normalizedAuthor(author);
  }

  /** {@code ddl/db.changelog-master.<ext>}, relative to the project root. */
  public Path ddlMaster() {
    return master("ddl");
  }

  /** {@code dml/db.changelog-master.<ext>}, relative to the project root. */
  public Path dmlMaster() {
    return master("dml");
  }

  /** {@code ddl/changesets/0001-example.<ext>}, relative to the project root. */
  public Path ddlExample() {
    return example("ddl");
  }

  /** {@code dml/changesets/0001-example.<ext>}, relative to the project root. */
  public Path dmlExample() {
    return example("dml");
  }

  /** Id of the example changeset of a stream ({@code ddl} or {@code dml}), for example {@code ddl-0001-example}. */
  public static String exampleChangesetId(String stream) {
    return Objects.requireNonNull(stream, "stream is required") + "-0001-example";
  }

  /** Every file the scaffold creates, relative to the project root, in display order. */
  public List<Path> files() {
    return List.of(Path.of(DESCRIPTOR_FILE), ddlMaster(), ddlExample(), dmlMaster(), dmlExample());
  }

  private Path master(String stream) {
    return Path.of(stream, "db.changelog-master." + format.masterExtension());
  }

  private Path example(String stream) {
    return Path.of(stream, "changesets", "0001-example." + format.exampleExtension());
  }

  private static String normalizedLogicalDatabase(String value) {
    try {
      return Environment.normalizedName(value);
    } catch (IllegalArgumentException exception) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED,
          "Logical database name is invalid: " + exception.getMessage(), exception);
    }
  }

  private static String normalizedAuthor(String value) {
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Author must not be empty");
    }
    if (normalized.length() > MAX_AUTHOR_LENGTH) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED,
          "Author must be at most " + MAX_AUTHOR_LENGTH + " characters");
    }
    if (LINE_BREAK.matcher(normalized).find()) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Author must not contain line breaks");
    }
    if (normalized.indexOf(':') >= 0) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Author must not contain ':'");
    }
    return normalized;
  }
}
