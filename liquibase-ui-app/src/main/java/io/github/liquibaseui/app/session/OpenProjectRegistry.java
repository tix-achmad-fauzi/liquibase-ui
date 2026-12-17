package io.github.liquibaseui.app.session;

import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Server-wide index of projects open in any browser session (docs/v7/TECH.md §7.1, §9.1), used by
 * the engine runtime to resolve a {@link ConnectionId} to its project root and settings.
 *
 * <p>Entries are keyed by project root and reference-counted per owner (a Vaadin session id, wired
 * in {@code ProjectSession}). An entry disappears when its last owner releases it. Re-registering a
 * project (for example after a save) replaces the snapshot, so the latest saved settings win.
 *
 * <p>A connection id found under two different roots (for example two clones of one repository) is
 * refused with {@code VALIDATION_FAILED} rather than guessed, so an operation never runs one
 * project's changelog against another's settings.
 */
@Component
public class OpenProjectRegistry implements ConnectionDescriptorLookup {

  private final Map<Path, Entry> entries = new LinkedHashMap<>();

  /** Records that {@code ownerId} has {@code project} open, replacing any older snapshot. */
  public synchronized void register(String ownerId, Project project) {
    requireOwner(ownerId);
    Objects.requireNonNull(project, "project is required");
    Path root = normalized(project.rootPath());
    Entry entry = entries.computeIfAbsent(root, ignored -> new Entry());
    entry.project = project;
    entry.owners.add(ownerId);
  }

  /** Releases {@code ownerId}'s reference to the project at {@code projectRoot}. */
  public synchronized void release(String ownerId, Path projectRoot) {
    requireOwner(ownerId);
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Path root = normalized(projectRoot);
    Entry entry = entries.get(root);
    if (entry != null && entry.owners.remove(ownerId) && entry.owners.isEmpty()) {
      entries.remove(root);
    }
  }

  /** Releases every project held by {@code ownerId} (session destroyed). */
  public synchronized void releaseAll(String ownerId) {
    requireOwner(ownerId);
    entries.values().forEach(entry -> entry.owners.remove(ownerId));
    entries.values().removeIf(entry -> entry.owners.isEmpty());
  }

  public synchronized boolean isOpen(Path projectRoot) {
    return entries.containsKey(normalized(Objects.requireNonNull(projectRoot, "projectRoot is required")));
  }

  @Override
  public synchronized Optional<ResolvedConnection> resolve(ConnectionId connectionId) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    List<ResolvedConnection> matches = entries.entrySet().stream()
        .flatMap(entry -> entry.getValue().project.connections().stream()
            .filter(connection -> connection.id().equals(connectionId))
            .map(connection -> new ResolvedConnection(
                entry.getKey(), connection, changelogs(entry.getValue().project, connection))))
        .toList();
    if (matches.size() > 1) {
      throw new CoreException(
          ErrorCode.VALIDATION_FAILED,
          "Connection " + connectionId.value() + " is open in more than one project; close one of them"
      );
    }
    return matches.stream().findFirst();
  }

  private static ChangelogRoots changelogs(Project project, DatabaseConnection connection) {
    return project.logicalDatabases().stream()
        .filter(database -> database.id().equals(connection.logicalDatabaseId()))
        .map(LogicalDatabase::changelogs)
        .findFirst()
        .orElseThrow(() -> new CoreException(
            ErrorCode.VALIDATION_FAILED,
            "Connection '" + connection.name() + "' refers to a logical database missing from the project"
        ));
  }

  private static Path normalized(Path root) {
    return root.toAbsolutePath().normalize();
  }

  private static void requireOwner(String ownerId) {
    Objects.requireNonNull(ownerId, "ownerId is required");
    if (ownerId.isBlank()) {
      throw new IllegalArgumentException("ownerId must not be blank");
    }
  }

  private static final class Entry {
    private Project project;
    private final Set<String> owners = new HashSet<>();
  }
}
