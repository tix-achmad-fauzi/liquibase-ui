package io.github.liquibaseui.engine.liquibase.changelog;

import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ChangelogInspector;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import liquibase.Labels;
import liquibase.change.Change;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.changelog.ChangeLogParameters;
import liquibase.exception.LiquibaseException;
import liquibase.parser.ChangeLogParserFactory;
import liquibase.resource.DirectoryResourceAccessor;
import liquibase.resource.ResourceAccessor;

public class LiquibaseChangelogInspector implements ChangelogInspector {

  /**
   * Validates the root changelog of a logical database. Keys and paths follow
   * {@link ChangelogPaths}: relative to the project root, as Liquibase records them.
   */
  @Override
  public ValidationResult validate(ConnectionId connectionId, Path projectRoot, Path changelogFile) {
    String entryPoint = ChangelogPaths.relativeInside(projectRoot, changelogFile);
    try {
      parseChangelog(projectRoot, entryPoint);
      return new ValidationResult(true, "Changelog is valid");
    } catch (Exception exception) {
      return new ValidationResult(false, exception.getMessage());
    }
  }

  /** Validates a standalone changelog file (generated output), rooted at its own folder. */
  public ValidationResult validate(ConnectionId connectionId, Path changelogFile) {
    Path absolute = changelogFile.toAbsolutePath().normalize();
    if (absolute.getParent() == null) {
      return new ValidationResult(false, "Changelog file must have a parent directory");
    }
    return validate(connectionId, absolute.getParent(), absolute.getFileName());
  }

  @Override
  public List<NormalizedChangeset> inspect(ConnectionId connectionId, Path projectRoot, Path changelogFile) {
    DatabaseChangeLog databaseChangeLog = parseChangelog(projectRoot, ChangelogPaths.relativeInside(projectRoot, changelogFile));
    List<ChangeSet> changeSets = databaseChangeLog.getChangeSets();
    List<NormalizedChangeset> normalized = new ArrayList<>(changeSets.size());
    int index = 0;
    for (ChangeSet changeSet : changeSets) {
      String rawChecksum = changeSet.generateCheckSum(liquibase.ChecksumVersion.latest()).toString();
      normalized.add(new NormalizedChangeset(
          index++,
          key(changeSet),
          new Checksum("LIQUIBASE", rawChecksum),
          contexts(changeSet),
          labels(changeSet),
          hasRollback(changeSet),
          primaryChangeType(changeSet),
          hasExtensionChangeType(changeSet)
      ));
    }
    return List.copyOf(normalized);
  }

  public List<ChangesetKey> findUnsafePromotionSemantics(ConnectionId connectionId, Path projectRoot, Path changelogFile) {
    DatabaseChangeLog databaseChangeLog = parseChangelog(projectRoot, ChangelogPaths.relativeInside(projectRoot, changelogFile));
    List<ChangesetKey> unsafe = new ArrayList<>();
    for (ChangeSet changeSet : databaseChangeLog.getChangeSets()) {
      if (changeSet.isAlwaysRun() || changeSet.isRunOnChange()) {
        unsafe.add(key(changeSet));
      }
    }
    return List.copyOf(unsafe);
  }

  /** Changeset key as the tracking table stores it: project-root-relative file, author, id. */
  public static ChangesetKey key(ChangeSet changeSet) {
    return new ChangesetKey(Path.of(DatabaseChangeLog.normalizePath(changeSet.getFilePath())), changeSet.getAuthor(),
        changeSet.getId());
  }

  private static DatabaseChangeLog parseChangelog(Path projectRoot, String entryPoint) {
    try (ResourceAccessor accessor = new DirectoryResourceAccessor(projectRoot.toAbsolutePath().normalize())) {
      return ChangeLogParserFactory.getInstance()
          .getParser(entryPoint, accessor)
          .parse(entryPoint, new ChangeLogParameters(), accessor);
    } catch (LiquibaseException exception) {
      throw new IllegalArgumentException("Invalid changelog: " + entryPoint, exception);
    } catch (Exception exception) {
      throw new IllegalStateException("Failed to inspect changelog: " + entryPoint, exception);
    }
  }

  private static boolean hasRollback(ChangeSet changeSet) {
    return changeSet.getRollback() != null && !changeSet.getRollback().getChanges().isEmpty();
  }

  private static Set<String> contexts(ChangeSet changeSet) {
    String context = changeSet.getContextFilter() == null ? "" : changeSet.getContextFilter().toString();
    return context.isBlank() ? Set.of() : Set.of(context);
  }

  private static Set<String> labels(ChangeSet changeSet) {
    Labels labels = changeSet.getLabels();
    String labelValue = labels == null ? "" : labels.toString();
    return labelValue.isBlank() ? Set.of() : Set.of(labelValue);
  }

  private static String primaryChangeType(ChangeSet changeSet) {
    if (changeSet.getChanges().isEmpty()) {
      return "unknown";
    }
    Change change = changeSet.getChanges().getFirst();
    String serializedName = change.getSerializedObjectName();
    if (serializedName == null || serializedName.trim().isEmpty()) {
      return change.getClass().getSimpleName();
    }
    return serializedName.trim();
  }

  private static boolean hasExtensionChangeType(ChangeSet changeSet) {
    for (Change change : changeSet.getChanges()) {
      String className = change.getClass().getName();
      if (!className.startsWith("liquibase.change.core.")) {
        return true;
      }
    }
    return false;
  }
}
