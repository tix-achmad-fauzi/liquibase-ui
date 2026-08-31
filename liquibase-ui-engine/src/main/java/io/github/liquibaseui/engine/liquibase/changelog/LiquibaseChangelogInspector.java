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

  @Override
  public ValidationResult validate(ConnectionId connectionId, Path changelogRoot) {
    try {
      parseChangelog(changelogRoot);
      return new ValidationResult(true, "Changelog is valid");
    } catch (Exception exception) {
      return new ValidationResult(false, exception.getMessage());
    }
  }

  @Override
  public List<NormalizedChangeset> inspect(ConnectionId connectionId, Path changelogRoot) {
    DatabaseChangeLog databaseChangeLog = parseChangelog(changelogRoot);
    List<ChangeSet> changeSets = databaseChangeLog.getChangeSets();
    List<NormalizedChangeset> normalized = new ArrayList<>(changeSets.size());
    int index = 0;
    for (ChangeSet changeSet : changeSets) {
      String rawChecksum = changeSet.generateCheckSum(liquibase.ChecksumVersion.latest()).toString();
      normalized.add(new NormalizedChangeset(
          index++,
          new ChangesetKey(Path.of(changeSet.getFilePath()), changeSet.getAuthor(), changeSet.getId()),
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

  public List<ChangesetKey> findUnsafePromotionSemantics(ConnectionId connectionId, Path changelogRoot) {
    DatabaseChangeLog databaseChangeLog = parseChangelog(changelogRoot);
    List<ChangesetKey> unsafe = new ArrayList<>();
    for (ChangeSet changeSet : databaseChangeLog.getChangeSets()) {
      if (changeSet.isAlwaysRun() || changeSet.isRunOnChange()) {
        unsafe.add(new ChangesetKey(Path.of(changeSet.getFilePath()), changeSet.getAuthor(), changeSet.getId()));
      }
    }
    return List.copyOf(unsafe);
  }

  private static DatabaseChangeLog parseChangelog(Path changelogRoot) {
    Path normalized = changelogRoot.toAbsolutePath().normalize();
    Path parent = normalized.getParent();
    if (parent == null) {
      throw new IllegalArgumentException("Changelog root must have a parent directory");
    }

    try (ResourceAccessor accessor = new DirectoryResourceAccessor(parent)) {
      String entryPoint = normalized.getFileName().toString();
      return ChangeLogParserFactory.getInstance()
          .getParser(entryPoint, accessor)
          .parse(entryPoint, new ChangeLogParameters(), accessor);
    } catch (LiquibaseException exception) {
      throw new IllegalArgumentException("Invalid changelog: " + changelogRoot, exception);
    } catch (Exception exception) {
      throw new IllegalStateException("Failed to inspect changelog: " + changelogRoot, exception);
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
