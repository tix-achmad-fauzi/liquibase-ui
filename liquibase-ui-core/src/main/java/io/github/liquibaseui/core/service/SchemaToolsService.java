package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogPlan;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Schema diff and generate-changelog (FR-17) over connections of the open project.
 *
 * <p>Generated changelogs stay inside the project root (docs/v7/TECH.md §10): the output is
 * resolved against the root, must not leave it lexically ({@code ../}), and the real path of the
 * file (or of its nearest existing parent) must also be inside the root's real path, so a symlink
 * cannot point the write elsewhere. Otherwise {@code PATH_OUTSIDE_ROOT}. Generating is planned
 * first; replacing an existing file needs the caller's explicit confirmation.
 */
public class SchemaToolsService {

  /** File types Liquibase writes a changelog in, chosen by extension. */
  static final Set<String> CHANGELOG_EXTENSIONS = Set.of("xml", "yaml", "yml", "json");

  private final SchemaToolsPort schemaToolsPort;

  public SchemaToolsService(SchemaToolsPort schemaToolsPort) {
    this.schemaToolsPort = Objects.requireNonNull(schemaToolsPort, "schemaToolsPort is required");
  }

  /** {@code VALIDATION_FAILED} when reference and target are the same connection. */
  public SchemaToolsPort.SchemaDiffResult diff(SchemaToolsPort.SchemaDiffRequest request) {
    Objects.requireNonNull(request, "request is required");
    if (request.referenceConnectionId().equals(request.targetConnectionId())) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Reference and target must be different connections");
    }
    return schemaToolsPort.diff(request);
  }

  /** Checks the output path without touching any database. */
  public GenerateChangelogPlan planGenerateChangelog(GenerateChangelogRequest request) {
    Objects.requireNonNull(request, "request is required");
    Output output = resolve(request.projectRoot(), request.outputPath());
    return new GenerateChangelogPlan(output.root().relativize(output.file()), Files.exists(output.file()));
  }

  /**
   * Generates into the planned file. An existing file is replaced only when
   * {@code overwriteConfirmed}; otherwise {@code VALIDATION_FAILED}.
   */
  public SchemaToolsPort.GenerateChangelogResult generateChangelog(
      GenerateChangelogRequest request,
      boolean overwriteConfirmed
  ) {
    Objects.requireNonNull(request, "request is required");
    Output output = resolve(request.projectRoot(), request.outputPath());
    if (Files.exists(output.file()) && !overwriteConfirmed) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Output file exists and overwrite was not confirmed");
    }
    return schemaToolsPort.generateChangelog(
        new GenerateChangelogRequest(request.sourceConnectionId(), output.root(), output.file()));
  }

  private record Output(Path root, Path file) {
  }

  private static Output resolve(Path projectRoot, Path outputPath) {
    Path root = realPath(projectRoot);
    Path file;
    try {
      file = root.resolve(outputPath).normalize();
    } catch (InvalidPathException invalid) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Output path is not a valid path", invalid);
    }
    if (!file.startsWith(root) || file.equals(root)) {
      throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Output path must stay inside the project root");
    }
    String name = file.getFileName().toString();
    int dot = name.lastIndexOf('.');
    if (dot < 1 || !CHANGELOG_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT))) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Output file must end in .xml, .yaml, .yml or .json");
    }
    // NOFOLLOW_LINKS: a dangling symlink counts as existing, so its (unresolvable) real path is
    // checked instead of letting the write follow it out of the root.
    Path existing = file;
    while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
      existing = existing.getParent();
    }
    if (!realPath(existing).startsWith(root)) {
      throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Output path resolves outside the project root");
    }
    if (Files.isDirectory(file)) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Output path is a directory");
    }
    return new Output(root, file);
  }

  private static Path realPath(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Path cannot be resolved", exception);
    }
  }
}
