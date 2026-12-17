package io.github.liquibaseui.app.service;

import io.github.liquibaseui.app.ui.WorkspaceFolderPicker;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionOperationLock;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.service.AuditService;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.StatusService;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.stereotype.Component;

/**
 * Deletes a changeset that has not run anywhere: removes its include from the stream's master and
 * deletes its file (docs/v12/PLAN.md, Assumptions 2-10). Blocking I/O: run it off the UI thread.
 *
 * <p>A changeset is deletable when every connection of the logical database reports it
 * {@code PENDING} in the stream's tracking table, it is the only changeset of a file directly in the
 * stream's {@code changesets/} folder, the master includes that file exactly once, and no other
 * master of the project uses the file.
 */
@Component
public class ChangesetDeletionService {

  private static final Logger LOG = LoggerFactory.getLogger(ChangesetDeletionService.class);

  /** Parsing does not touch a database; the inspector port still takes a connection id. */
  private static final ConnectionId NO_CONNECTION = new ConnectionId(new UUID(0, 0));
  private static final int MAX_PARALLEL_READS = 8;

  private final ChangelogService changelogService;
  private final StatusService statusService;
  private final AuditService auditService;
  private final ConnectionOperationLock connectionLock;
  private final MasterChangelogLocks masterLocks;
  private final FileRemover fileRemover;

  @Autowired
  public ChangesetDeletionService(ChangelogService changelogService, StatusService statusService,
      AuditService auditService, ConnectionOperationLock connectionLock, MasterChangelogLocks masterLocks) {
    this(changelogService, statusService, auditService, connectionLock, masterLocks, Files::delete);
  }

  ChangesetDeletionService(ChangelogService changelogService, StatusService statusService,
      AuditService auditService, ConnectionOperationLock connectionLock, MasterChangelogLocks masterLocks,
      FileRemover fileRemover) {
    this.changelogService = Objects.requireNonNull(changelogService, "changelogService is required");
    this.statusService = Objects.requireNonNull(statusService, "statusService is required");
    this.auditService = Objects.requireNonNull(auditService, "auditService is required");
    this.connectionLock = Objects.requireNonNull(connectionLock, "connectionLock is required");
    this.masterLocks = Objects.requireNonNull(masterLocks, "masterLocks is required");
    this.fileRemover = Objects.requireNonNull(fileRemover, "fileRemover is required");
  }

  /**
   * What may be deleted in each stream the logical database has. A stream whose master cannot be
   * read has nothing deletable and no blocker, because the page already reports that changelog.
   */
  public Map<ChangelogStream, StreamDeletability> deletability(Path projectRoot, Project project,
      LogicalDatabase logicalDatabase) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(project, "project is required");
    Objects.requireNonNull(logicalDatabase, "logicalDatabase is required");
    Map<ChangelogStream, StreamDeletability> result = new EnumMap<>(ChangelogStream.class);
    for (ChangelogStream stream : ChangelogStream.values()) {
      if (stream.isAvailable(logicalDatabase)) {
        result.put(stream, deletability(projectRoot, project, logicalDatabase, stream));
      }
    }
    return result;
  }

  private StreamDeletability deletability(Path projectRoot, Project project, LogicalDatabase logicalDatabase,
      ChangelogStream stream) {
    StreamTarget target;
    List<NormalizedChangeset> changesets;
    try {
      target = resolve(projectRoot, logicalDatabase, stream);
      changesets = list(target.root(), target.relativeMaster());
    } catch (CoreException exception) {
      LOG.warn("Deletability: {} changelog of {} unreadable ({})", stream, logicalDatabase.name(),
          exception.getCode());
      return new StreamDeletability(Set.of(), Set.of(), Optional.empty());
    }
    Readings readings = readStatuses(project, connections(project, logicalDatabase), stream);
    if (readings.blocker().isPresent()) {
      return new StreamDeletability(Set.of(), Set.of(), readings.blocker());
    }
    String masterText = decode(read(target.master())).orElse(null);
    Set<Path> usedElsewhere = filesOfOtherMasters(target.root(), project, logicalDatabase, stream);
    Set<ChangesetKey> deletable = new LinkedHashSet<>();
    Set<ChangesetKey> notDeletable = new LinkedHashSet<>();
    for (NormalizedChangeset changeset : changesets) {
      ChangesetKey key = changeset.key();
      if (!readings.pendingEverywhere(key)) {
        continue;
      }
      boolean eligible = masterText != null && removal(target, key, masterText, usedElsewhere).isPresent();
      (eligible ? deletable : notDeletable).add(key);
    }
    return new StreamDeletability(deletable, notDeletable, Optional.empty());
  }

  /**
   * Re-checks under the master and connection locks, then deletes. Every attempt is audited.
   *
   * @throws CoreException {@code CHANGESET_NOT_PENDING} when a database already records it;
   *     {@code CHANGESET_NOT_DELETABLE} when it is not alone in its own included file; the code of
   *     the read failure when a database cannot be read; {@code CHANGELOG_INVALID} when the edited
   *     master does not parse or still lists it. Nothing is changed in any of these cases.
   */
  public Deletion delete(Path projectRoot, Project project, LogicalDatabase logicalDatabase, ChangelogStream stream,
      ChangesetKey key) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(project, "project is required");
    Objects.requireNonNull(logicalDatabase, "logicalDatabase is required");
    Objects.requireNonNull(stream, "stream is required");
    Objects.requireNonNull(key, "key is required");
    Path relativeMaster = stream.requireMaster(logicalDatabase);
    try {
      StreamTarget target = resolve(projectRoot, logicalDatabase, stream);
      List<DatabaseConnection> connections = connections(project, logicalDatabase);
      masterLocks.withLock(target.master(), () -> withConnectionLocks(connections, 0, () -> {
        deleteLocked(target, project, logicalDatabase, stream, key, connections);
        return null;
      }));
    } catch (CoreException exception) {
      audit(project, logicalDatabase, key, relativeMaster, exception.getCode());
      throw exception;
    } catch (RuntimeException exception) {
      audit(project, logicalDatabase, key, relativeMaster, ErrorCode.UNEXPECTED_ENGINE_ERROR);
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to delete the changeset", exception);
    }
    LOG.info("Deleted changeset {} by {} from {}", key.id(), key.author(), relativeMaster);
    return new Deletion(audit(project, logicalDatabase, key, relativeMaster, null));
  }

  private void deleteLocked(StreamTarget target, Project project, LogicalDatabase logicalDatabase, ChangelogStream stream,
      ChangesetKey key, List<DatabaseConnection> connections) {
    Readings readings = readStatuses(project, connections, stream);
    if (readings.blocker().isPresent()) {
      Blocker blocker = readings.blocker().get();
      throw new CoreException(blocker.code(), "Cannot read environment " + blocker.environmentName());
    }
    if (!readings.pendingEverywhere(key)) {
      throw new CoreException(ErrorCode.CHANGESET_NOT_PENDING, "The changeset is not pending everywhere: " + key.id());
    }
    byte[] original = read(target.master());
    Removal removal = decode(original)
        .flatMap(text -> removal(target, key, text,
            filesOfOtherMasters(target.root(), project, logicalDatabase, stream)))
        .orElseThrow(() -> new CoreException(ErrorCode.CHANGESET_NOT_DELETABLE,
            "The changeset is not alone in its own file included by the master: " + key.id()));
    boolean done = false;
    try {
      Files.write(target.master(), removal.editedMaster().getBytes(StandardCharsets.UTF_8));
      requireUnlisted(target, key);
      fileRemover.delete(removal.file());
      done = true;
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to delete the changeset", exception);
    } finally {
      if (!done) {
        restore(target.master(), original);
      }
    }
  }

  /**
   * The file to delete and the master text without its include, or empty when the changeset does
   * not have the deletable shape.
   */
  private Optional<Removal> removal(StreamTarget target, ChangesetKey key, String masterText, Set<Path> usedElsewhere) {
    try {
      Path listed = target.root().resolve(key.path());
      Path file = WorkspaceFolderPicker.requireInside(target.root(), key.path());
      Path folder = WorkspaceFolderPicker.requireInside(target.root(),
          target.master().resolveSibling(ChangesetAuthoringService.CHANGESETS_FOLDER));
      if (Files.isSymbolicLink(listed) || !Files.isRegularFile(file) || !folder.equals(file.getParent())
          || usedElsewhere.contains(key.path())) {
        return Optional.empty();
      }
      List<NormalizedChangeset> inFile = list(target.root(), key.path());
      if (inFile.size() != 1 || !inFile.getFirst().key().equals(key)) {
        return Optional.empty();
      }
      return withoutInclude(target, file, masterText).map(edited -> new Removal(file, edited));
    } catch (CoreException exception) {
      LOG.debug("Changeset {} is not deletable ({})", key.id(), exception.getCode());
      return Optional.empty();
    }
  }

  /** Tries both spellings of the include; exactly one of them must remove exactly one element. */
  private static Optional<String> withoutInclude(StreamTarget target, Path file, String masterText) {
    MasterChangelogEditor editor = MasterChangelogEditor.forMaster(target.master());
    Set<String> spellings = new LinkedHashSet<>();
    spellings.add(ChangesetAuthoringService.CHANGESETS_FOLDER + "/" + file.getFileName());
    spellings.add(target.root().relativize(file).toString().replace('\\', '/'));
    List<String> edits = new ArrayList<>();
    for (String spelling : spellings) {
      try {
        edits.add(editor.withoutInclude(masterText, spelling));
      } catch (CoreException exception) {
        LOG.debug("No single include spelled {}", spelling);
      }
    }
    return edits.size() == 1 ? Optional.of(edits.getFirst()) : Optional.empty();
  }

  /**
   * Files listed by any other master of the project, including the same master used by another
   * logical database, whose tracking tables are not checked here.
   */
  private Set<Path> filesOfOtherMasters(Path root, Project project, LogicalDatabase logicalDatabase,
      ChangelogStream stream) {
    Set<Path> files = new HashSet<>();
    for (LogicalDatabase other : project.logicalDatabases()) {
      for (ChangelogStream otherStream : ChangelogStream.values()) {
        if (!otherStream.isAvailable(other) || (other.id().equals(logicalDatabase.id()) && otherStream == stream)) {
          continue;
        }
        try {
          Path master = resolve(root, other, otherStream).relativeMaster();
          list(root, master).forEach(changeset -> files.add(changeset.key().path()));
        } catch (CoreException exception) {
          LOG.debug("Skipping unreadable {} changelog of {}", otherStream, other.name());
        }
      }
    }
    return files;
  }

  private static StreamTarget resolve(Path projectRoot, LogicalDatabase logicalDatabase, ChangelogStream stream) {
    Path root = WorkspaceFolderPicker.requireInside(projectRoot, Path.of("."));
    Path master = WorkspaceFolderPicker.requireInside(projectRoot, stream.requireMaster(logicalDatabase));
    return new StreamTarget(root, master, root.relativize(master));
  }

  private List<NormalizedChangeset> list(Path root, Path changelog) {
    try {
      return changelogService.list(NO_CONNECTION, root, changelog);
    } catch (CoreException exception) {
      throw exception;
    } catch (RuntimeException exception) {
      // The parser also throws NullPointerException, for example on a changeset with no author.
      throw new CoreException(ErrorCode.CHANGELOG_INVALID, "The changelog cannot be parsed", exception);
    }
  }

  private void requireUnlisted(StreamTarget target, ChangesetKey key) {
    if (!changelogService.validate(NO_CONNECTION, target.root(), target.relativeMaster()).valid()
        || list(target.root(), target.relativeMaster()).stream().anyMatch(value -> value.key().equals(key))) {
      throw new CoreException(ErrorCode.CHANGELOG_INVALID, "The master is invalid or still lists the changeset");
    }
  }

  private static List<DatabaseConnection> connections(Project project, LogicalDatabase logicalDatabase) {
    return project.connections().stream()
        .filter(connection -> connection.logicalDatabaseId().equals(logicalDatabase.id()))
        .sorted(Comparator.comparing(connection -> connection.id().value()))
        .toList();
  }

  /** Nests the locks in the order of {@code connections}, which is sorted by id to avoid deadlocks. */
  private <T> T withConnectionLocks(List<DatabaseConnection> connections, int index,
      ConnectionOperationLock.LockedOperation<T> operation) {
    if (index == connections.size()) {
      return operation.run();
    }
    return connectionLock.withLock(connections.get(index).id(),
        () -> withConnectionLocks(connections, index + 1, operation));
  }

  /** Reads the stream's statuses of every connection in parallel, keeping the caller's security context. */
  private Readings readStatuses(Project project, List<DatabaseConnection> connections, ChangelogStream stream) {
    if (connections.isEmpty()) {
      return new Readings(List.of(), Optional.empty());
    }
    String trackingTable = stream == ChangelogStream.DDL
        ? ChangelogRoots.DDL_TRACKING_TABLE
        : ChangelogRoots.DML_TRACKING_TABLE;
    try (ExecutorService parallel = new DelegatingSecurityContextExecutorService(
        Executors.newFixedThreadPool(Math.min(connections.size(), MAX_PARALLEL_READS),
            Thread.ofVirtual().factory()))) {
      List<Future<List<ChangesetStatus>>> futures = connections.stream()
          .map(connection -> parallel.submit(() -> statusService.status(connection.id(), trackingTable)))
          .toList();
      List<List<ChangesetStatus>> statuses = new ArrayList<>();
      for (int index = 0; index < futures.size(); index++) {
        try {
          statuses.add(futures.get(index).get());
        } catch (ExecutionException exception) {
          ErrorCode code = exception.getCause() instanceof CoreException core
              ? core.getCode()
              : ErrorCode.UNEXPECTED_ENGINE_ERROR;
          String environment = environmentName(project, connections.get(index));
          LOG.warn("Deletability: environment {} unavailable ({})", environment, code);
          return new Readings(List.of(), Optional.of(new Blocker(environment, code)));
        } catch (InterruptedException exception) {
          parallel.shutdownNow();
          Thread.currentThread().interrupt();
          throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Status read interrupted", exception);
        }
      }
      return new Readings(statuses, Optional.empty());
    }
  }

  private static String environmentName(Project project, DatabaseConnection connection) {
    return project.environments().stream()
        .filter(environment -> environment.id().equals(connection.environmentId()))
        .map(Environment::name)
        .findFirst()
        .orElse(connection.name());
  }

  /** @return {@code false} when the event could not be written; the attempt's outcome stands. */
  private boolean audit(Project project, LogicalDatabase logicalDatabase, ChangesetKey key, Path master,
      ErrorCode failure) {
    try {
      auditService.recordChangesetDeletion(project, logicalDatabase, key, key.path(), master, failure);
      return true;
    } catch (RuntimeException exception) {
      LOG.error("Could not audit the deletion of changeset {} by {} from {}", key.id(), key.author(), master,
          exception);
      return false;
    }
  }

  private static byte[] read(Path file) {
    try {
      return Files.readAllBytes(file);
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Failed to read the master changelog", exception);
    }
  }

  /** Strict UTF-8: a master that is not valid UTF-8 would not round-trip, so it is never edited. */
  private static Optional<String> decode(byte[] content) {
    try {
      return Optional.of(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString());
    } catch (CharacterCodingException exception) {
      return Optional.empty();
    }
  }

  private static void restore(Path master, byte[] original) {
    try {
      Files.write(master, original);
    } catch (IOException exception) {
      LOG.error("Could not restore the master changelog {}", master.getFileName(), exception);
    }
  }

  /**
   * @param deletable    pending changesets that can be deleted
   * @param notDeletable pending changesets whose file or include does not allow it
   * @param blocker      set when a database could not be read; both sets are then empty
   */
  public record StreamDeletability(Set<ChangesetKey> deletable, Set<ChangesetKey> notDeletable,
      Optional<Blocker> blocker) {
  }

  /** The environment that could not be read, and why. */
  public record Blocker(String environmentName, ErrorCode code) {
  }

  /** @param audited {@code false} when the changeset was deleted but the audit write failed */
  public record Deletion(boolean audited) {
  }

  /** Deletes the changeset file; replaced in tests to force a failure. */
  @FunctionalInterface
  interface FileRemover {

    void delete(Path file) throws IOException;
  }

  /** A stream's master: real project root, real master path and the master relative to the root. */
  private record StreamTarget(Path root, Path master, Path relativeMaster) {
  }

  private record Removal(Path file, String editedMaster) {
  }

  private record Readings(List<List<ChangesetStatus>> statuses, Optional<Blocker> blocker) {

    /** Every database lists the key, and only as {@code PENDING}. No databases: nothing has run it. */
    boolean pendingEverywhere(ChangesetKey key) {
      return statuses.stream().allMatch(database -> {
        List<ChangesetStatus> matches = database.stream().filter(status -> status.key().equals(key)).toList();
        return !matches.isEmpty()
            && matches.stream().allMatch(status -> status.state() == ChangesetState.PENDING);
      });
    }
  }
}
