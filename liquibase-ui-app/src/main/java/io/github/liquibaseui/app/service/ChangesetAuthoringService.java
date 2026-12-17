package io.github.liquibaseui.app.service;

import io.github.liquibaseui.app.ui.WorkspaceFolderPicker;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Writes one SQL changeset to a new changelog file inside the project root and validates it (FR-18).
 *
 * <p>The project root comes from the caller ({@code ProjectSession}), never from {@code user.dir}.
 * The file must stay inside the root by real path (docs/v7/TECH.md §10). An existing file is never
 * replaced, and a file that Liquibase cannot parse is removed again. Blocking I/O: run it off the
 * UI thread.
 */
@Component
public class ChangesetAuthoringService {

  private static final Logger LOG = LoggerFactory.getLogger(ChangesetAuthoringService.class);

  /** Folder next to a stream's master that holds its new changeset files. */
  public static final String CHANGESETS_FOLDER = "changesets";

  /** Bare file name as typed by the user, before the format's extension is appended. */
  private static final Pattern FILE_NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,149}$");

  private final LiquibaseChangelogInspector changelogInspector = new LiquibaseChangelogInspector();
  private final Clock clock;
  private final ChangesetIdGenerator idGenerator;
  private final Function<Path, MasterChangelogEditor> masterEditors;
  /** One lock per master real path (single server node, docs/v11/PLAN.md Assumption 11). */
  private final ConcurrentHashMap<Path, ReentrantLock> masterLocks = new ConcurrentHashMap<>();

  /** Ids are stamped with the hour of {@code clock}, rendered in the server's time zone. */
  @Autowired
  public ChangesetAuthoringService(Clock clock) {
    this(clock, new ChangesetIdGenerator());
  }

  ChangesetAuthoringService(Clock clock, ChangesetIdGenerator idGenerator) {
    this(clock, idGenerator, MasterChangelogEditor::forMaster);
  }

  ChangesetAuthoringService(Clock clock, ChangesetIdGenerator idGenerator,
      Function<Path, MasterChangelogEditor> masterEditors) {
    this.clock = Objects.requireNonNull(clock, "clock is required");
    this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator is required");
    this.masterEditors = Objects.requireNonNull(masterEditors, "masterEditors is required");
  }

  /**
   * The id a changeset titled {@code title} would get now: {@code <YYYYMMDDHH>-<sequence>-<title>}.
   * A preview only; the final id is computed again when the changeset is generated. The sequence is
   * the highest one used in the stream's changesets or in the file names of its {@code changesets/}
   * folder, plus one. A missing master or folder counts as empty.
   *
   * @throws CoreException {@code VALIDATION_FAILED} when the title has no usable characters;
   *     {@code CHANGELOG_STREAM_UNAVAILABLE} when there is no master for the stream;
   *     {@code PATH_OUTSIDE_ROOT} when the master or folder leaves the project root;
   *     {@code CHANGELOG_INVALID} when the master cannot be parsed
   */
  public String previewId(Path projectRoot, LogicalDatabase logicalDatabase, ChangelogStream stream, String title) {
    Objects.requireNonNull(title, "title is required");
    String slug = ChangesetIdGenerator.slug(title)
        .orElseThrow(() -> new CoreException(ErrorCode.VALIDATION_FAILED, "Title has no usable characters"));
    Path folder = changesetsFolder(projectRoot, logicalDatabase, stream);
    Path root = WorkspaceFolderPicker.requireInside(projectRoot, Path.of("."));
    Path master = WorkspaceFolderPicker.requireInside(projectRoot, stream.requireMaster(logicalDatabase));
    long sequence = ChangesetIdGenerator.nextSequence(changesetIds(root, master), fileNamesIn(folder));
    return idGenerator.id(clock.instant(), sequence, slug);
  }

  /** Ids of every changeset the master lists (any author, any file); empty when the master file is missing. */
  private List<String> changesetIds(Path root, Path master) {
    if (!Files.isRegularFile(master)) {
      return List.of();
    }
    try {
      return changelogInspector.inspect(ConnectionId.random(), root, root.relativize(master)).stream()
          .map(changeset -> changeset.key().id())
          .toList();
    } catch (IllegalArgumentException | IllegalStateException exception) {
      throw new CoreException(ErrorCode.CHANGELOG_INVALID, "The master changelog cannot be parsed", exception);
    }
  }

  private static List<String> fileNamesIn(Path folder) {
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    try (var entries = Files.list(folder)) {
      List<String> names = new ArrayList<>();
      entries.forEach(entry -> names.add(entry.getFileName().toString()));
      return names;
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to list the changesets folder", exception);
    }
  }

  /**
   * Whether a new changeset file named {@code fileName} may be written into the stream's
   * {@code changesets/} folder.
   *
   * @param fileName the name as typed; the format's extension is appended when it is missing
   * @throws CoreException {@code CHANGELOG_STREAM_UNAVAILABLE} when the logical database has no master
   *     for {@code stream}
   */
  public OutputStatus checkOutput(Path projectRoot, LogicalDatabase logicalDatabase, ChangelogStream stream,
      String fileName, AuthoringFormat format) {
    Objects.requireNonNull(fileName, "fileName is required");
    Objects.requireNonNull(format, "format is required");
    Path folder;
    try {
      folder = changesetsFolder(projectRoot, logicalDatabase, stream);
    } catch (CoreException exception) {
      if (exception.getCode() == ErrorCode.PATH_OUTSIDE_ROOT) {
        return OutputStatus.OUTSIDE_PROJECT;
      }
      throw exception;
    }
    Optional<String> name = fileNameFor(fileName, format);
    if (name.isEmpty()) {
      return OutputStatus.INVALID_NAME;
    }
    // NOFOLLOW_LINKS: a dangling symlink also occupies the name.
    return Files.exists(folder.resolve(name.get()), LinkOption.NOFOLLOW_LINKS)
        ? OutputStatus.EXISTS
        : OutputStatus.AVAILABLE;
  }

  /**
   * The folder new changesets of {@code stream} go to: {@code changesets/} next to the stream's
   * master, as a real path inside the project root. The folder may not exist yet.
   *
   * @throws CoreException {@code CHANGELOG_STREAM_UNAVAILABLE} when there is no master for the stream;
   *     {@code PATH_OUTSIDE_ROOT} when the master or the folder leaves the project root
   */
  public Path changesetsFolder(Path projectRoot, LogicalDatabase logicalDatabase, ChangelogStream stream) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(logicalDatabase, "logicalDatabase is required");
    Objects.requireNonNull(stream, "stream is required");
    Path master = WorkspaceFolderPicker.requireInside(projectRoot, stream.requireMaster(logicalDatabase));
    return WorkspaceFolderPicker.requireInside(projectRoot, master.resolveSibling(CHANGESETS_FOLDER));
  }

  /**
   * The file name a new changeset gets: the typed name, trimmed, plus the format's extension unless
   * it already ends with one. Empty when the name is not a bare, safe file name (no separators, no
   * leading dot, blank, over 150 characters).
   */
  static Optional<String> fileNameFor(String typed, AuthoringFormat format) {
    Objects.requireNonNull(typed, "typed is required");
    Objects.requireNonNull(format, "format is required");
    String name = typed.trim();
    if (!FILE_NAME.matcher(name).matches()) {
      return Optional.empty();
    }
    return Optional.of(format.matches(Path.of(name)) ? name : name + format.extension());
  }

  /**
   * Authors one changeset into a stream: generates its id, writes the changeset file into the
   * stream's {@code changesets/} folder, appends an include of it to the stream's master changelog
   * and validates the master with Liquibase (docs/v11/PLAN.md Assumptions 5-11).
   *
   * <p>Everything from the id computation to the validation runs under a lock keyed by the master's
   * real path, so concurrent callers get different sequences and neither include is lost. When any
   * step fails the new file is deleted and the master is restored byte for byte. The final id is
   * computed here, so it may differ from an earlier {@link #previewId}; a request without a file
   * name names the file after the final id.
   *
   * @throws CoreException {@code CHANGELOG_STREAM_UNAVAILABLE} when there is no master for the stream;
   *     {@code PATH_OUTSIDE_ROOT} when the master or target leaves the project root;
   *     {@code VALIDATION_FAILED} when the title or file name is invalid, the master file is missing
   *     or the changeset file already exists; {@code CHANGELOG_MASTER_UNSUPPORTED} when the master
   *     cannot be edited; {@code CHANGESET_ID_EXISTS} when the stream already has the generated id;
   *     {@code CHANGELOG_INVALID} when Liquibase cannot parse the master or the result
   */
  public GeneratedChangeset generateAndValidate(StreamAuthoringRequest request) {
    Objects.requireNonNull(request, "request is required");
    String slug = ChangesetIdGenerator.slug(request.title())
        .orElseThrow(() -> new CoreException(ErrorCode.VALIDATION_FAILED, "Title has no usable characters"));
    Path root = WorkspaceFolderPicker.requireInside(request.projectRoot(), Path.of("."));
    Path master = WorkspaceFolderPicker.requireInside(request.projectRoot(),
        request.stream().requireMaster(request.logicalDatabase()));
    if (!Files.isRegularFile(master)) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "The master changelog does not exist");
    }
    // Before any write: an unsupported master format is refused up front.
    MasterChangelogEditor editor = masterEditors.apply(master);
    ReentrantLock lock = masterLocks.computeIfAbsent(master, key -> new ReentrantLock());
    lock.lock();
    try {
      return generateLocked(request, slug, root, master, editor);
    } finally {
      lock.unlock();
    }
  }

  /** The critical section of {@link #generateAndValidate(StreamAuthoringRequest)}. */
  private GeneratedChangeset generateLocked(StreamAuthoringRequest request, String slug, Path root, Path master,
      MasterChangelogEditor editor) {
    Path relativeMaster = root.relativize(master);
    Path folder = changesetsFolder(request.projectRoot(), request.logicalDatabase(), request.stream());
    byte[] originalMaster = readBytes(master);
    List<String> existingIds = changesetIds(root, master);
    long sequence = ChangesetIdGenerator.nextSequence(existingIds, fileNamesIn(folder));
    String id = idGenerator.id(clock.instant(), sequence, slug);
    if (existingIds.contains(id)) {
      throw new CoreException(ErrorCode.CHANGESET_ID_EXISTS, "The stream already has a changeset with id " + id);
    }
    String typedName = request.fileName() == null ? id : request.fileName();
    requireAvailable(checkOutput(request.projectRoot(), request.logicalDatabase(), request.stream(), typedName,
        request.format()));
    Path file = folder.resolve(fileNameFor(typedName, request.format()).orElseThrow());
    // Computed before anything is written: an unrecognised master shape fails here.
    String editedMaster = editor.withInclude(decode(originalMaster), CHANGESETS_FOLDER + "/" + file.getFileName());

    Changeset changeset = new Changeset(id, request.author(), request.comment(), request.sql(), request.rollbackSql());
    boolean fileWritten = false;
    boolean masterTouched = false;
    boolean done = false;
    try {
      write(file, request.format(), changeset);
      fileWritten = true;
      masterTouched = true;
      writeBytes(master, editedMaster.getBytes(StandardCharsets.UTF_8));
      requireListed(root, relativeMaster, id, request.author());
      done = true;
      return new GeneratedChangeset(id, file, master);
    } finally {
      if (!done) {
        if (masterTouched) {
          restore(master, originalMaster);
        }
        if (fileWritten) {
          deleteQuietly(file);
        }
      }
    }
  }

  /** The edited master must parse, and Liquibase must list the new changeset from it. */
  private void requireListed(Path root, Path relativeMaster, String id, String author) {
    if (!changelogInspector.validate(ConnectionId.random(), root, relativeMaster).valid()) {
      throw new CoreException(ErrorCode.CHANGELOG_INVALID, "The master changelog is invalid after adding the include");
    }
    boolean listed = changelogInspector.inspect(ConnectionId.random(), root, relativeMaster).stream()
        .map(NormalizedChangeset::key)
        .anyMatch(key -> key.id().equals(id) && key.author().equals(author));
    if (!listed) {
      throw new CoreException(ErrorCode.CHANGELOG_INVALID, "The master changelog does not list the new changeset");
    }
  }

  private static byte[] readBytes(Path file) {
    try {
      return Files.readAllBytes(file);
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to read the master changelog", exception);
    }
  }

  private static void writeBytes(Path file, byte[] content) {
    try {
      Files.write(file, content);
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to write the master changelog", exception);
    }
  }

  /** Strict UTF-8: a master that is not valid UTF-8 would not round-trip, so it is refused. */
  private static String decode(byte[] content) {
    try {
      return StandardCharsets.UTF_8.newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(content))
          .toString();
    } catch (CharacterCodingException exception) {
      throw new CoreException(ErrorCode.CHANGELOG_MASTER_UNSUPPORTED, "The master changelog is not valid UTF-8",
          exception);
    }
  }

  private static void restore(Path master, byte[] original) {
    try {
      Files.write(master, original);
    } catch (IOException exception) {
      LOG.error("Could not restore the master changelog {}", master.getFileName(), exception);
    }
  }

  private static void requireAvailable(OutputStatus status) {
    switch (status) {
      case OUTSIDE_PROJECT ->
          throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Output path must stay inside the project root");
      case INVALID_NAME -> throw new CoreException(ErrorCode.VALIDATION_FAILED, "Output file name is invalid");
      case EXISTS -> throw new CoreException(ErrorCode.VALIDATION_FAILED, "Output file already exists");
      case AVAILABLE -> {
        // Written by the caller.
      }
    }
  }

  /** Creates {@code file} (never replacing one), writes the changeset and validates it with Liquibase. */
  private Path write(Path file, AuthoringFormat format, Changeset changeset) {
    String content = format == AuthoringFormat.XML ? asXml(changeset) : asYaml(changeset);
    createNew(file);
    boolean valid = false;
    try {
      Files.writeString(file, content);
      valid = changelogInspector.validate(ConnectionId.random(), file).valid();
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to write the changeset file", exception);
    } finally {
      if (!valid) {
        deleteQuietly(file);
      }
    }
    if (!valid) {
      throw new CoreException(ErrorCode.CHANGELOG_INVALID, "Generated changelog is invalid");
    }
    return file;
  }

  /** Atomic create: fails instead of replacing a file that appeared since the check. */
  private static void createNew(Path file) {
    try {
      Files.createDirectories(file.getParent());
      Files.createFile(file);
    } catch (FileAlreadyExistsException exception) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Output file already exists", exception);
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to create the changeset file", exception);
    }
  }

  private static void deleteQuietly(Path file) {
    try {
      Files.deleteIfExists(file);
    } catch (IOException exception) {
      LOG.warn("Could not remove the incomplete changeset file", exception);
    }
  }

  /** Everything one changeset file needs; {@code rollbackSql} is {@code null} for no rollback block. */
  private record Changeset(String id, String author, String comment, String sql, String rollbackSql) {
  }

  private static String asXml(Changeset changeset) {
    String rollback = changeset.rollbackSql() == null
        ? ""
        : "\n        <rollback><![CDATA[" + cdata(changeset.rollbackSql()) + "]]></rollback>";
    return """
        <?xml version="1.0" encoding="UTF-8"?>
        <databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
                           xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                           xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
                           http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-4.23.xsd">
            <changeSet id="%s" author="%s">
                <comment>%s</comment>
                <sql><![CDATA[%s]]></sql>%s
            </changeSet>
        </databaseChangeLog>
        """.formatted(
        escapedXml(changeset.id()),
        escapedXml(changeset.author()),
        escapedXml(changeset.comment()),
        cdata(changeset.sql()),
        rollback
    );
  }

  private static String asYaml(Changeset changeset) {
    String rollback = changeset.rollbackSql() == null
        ? ""
        // Explicit indentation: a text block would strip it. Aligned with "changes:" above.
        : "\n      rollback:\n        - sql:\n            sql: |\n              "
            + indentedBlock(changeset.rollbackSql());
    return """
        databaseChangeLog:
          - changeSet:
              id: %s
              author: %s
              comment: %s
              changes:
                - sql:
                    sql: |
                      %s%s
        """.formatted(
        quotedYaml(changeset.id()),
        quotedYaml(changeset.author()),
        quotedYaml(changeset.comment()),
        indentedBlock(changeset.sql()),
        rollback
    );
  }

  /** "]]>" would end the CDATA section; split it across two. */
  private static String cdata(String sql) {
    return sql.replace("]]>", "]]]]><![CDATA[>");
  }

  /** Continuation lines of a YAML block scalar, aligned with its first line. */
  private static String indentedBlock(String sql) {
    return sql.replaceAll("\\R", "\n              ");
  }

  /** A double-quoted YAML scalar, so ids like {@code 001} stay text and {@code : # {}} are literal. */
  private static String quotedYaml(String value) {
    return '"' + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replaceAll("\\R", "\\\\n")
        .replace("\t", "\\t") + '"';
  }

  private static String escapedXml(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }

  /**
   * Outcome of {@link #generateAndValidate(StreamAuthoringRequest)}.
   *
   * @param changesetId the final id, which may differ from the preview
   * @param file        real path of the new changeset file
   * @param master      real path of the master changelog that now includes it
   */
  public record GeneratedChangeset(String changesetId, Path file, Path master) {
  }

  /**
   * One changeset to author into a stream of a logical database.
   *
   * @param fileName    bare file name as typed, or {@code null} to name the file after the changeset id;
   *                    an invalid or blank name is reported by {@link #checkOutput}, not here
   * @param rollbackSql optional; {@code null} or blank means no rollback block
   */
  public record StreamAuthoringRequest(
      Path projectRoot,
      LogicalDatabase logicalDatabase,
      ChangelogStream stream,
      String title,
      String fileName,
      AuthoringFormat format,
      String author,
      String comment,
      String sql,
      String rollbackSql
  ) {
    public StreamAuthoringRequest {
      Objects.requireNonNull(projectRoot, "projectRoot is required");
      Objects.requireNonNull(logicalDatabase, "logicalDatabase is required");
      Objects.requireNonNull(stream, "stream is required");
      Objects.requireNonNull(format, "format is required");
      title = normalized(title, "title");
      fileName = fileName == null ? null : fileName.trim();
      author = normalized(author, "author");
      comment = normalized(comment, "comment");
      sql = normalized(sql, "sql");
      rollbackSql = rollbackSql == null || rollbackSql.isBlank() ? null : rollbackSql.trim();
    }
  }

  public enum AuthoringFormat {
    XML(".xml"),
    YAML(".yaml", ".yml");

    private final List<String> extensions;

    AuthoringFormat(String... extensions) {
      this.extensions = List.of(extensions);
    }

    /** The extension a new file of this format gets, with the dot. */
    public String extension() {
      return extensions.getFirst();
    }

    boolean matches(Path file) {
      String name = file.getFileName() == null ? "" : file.getFileName().toString().toLowerCase(Locale.ROOT);
      return extensions.stream().anyMatch(extension -> name.endsWith(extension) && name.length() > extension.length());
    }
  }

  /** Result of {@link #checkOutput}; only {@code AVAILABLE} can be written. */
  public enum OutputStatus {
    AVAILABLE,
    EXISTS,
    OUTSIDE_PROJECT,
    /** The typed file name is blank, has a separator or a leading dot, or is too long. */
    INVALID_NAME
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }
}
