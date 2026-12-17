package io.github.liquibaseui.app.presentation;

import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import java.util.List;
import java.util.Objects;

/** Maps normalized changesets (DDL or DML stream) to read-only changelog rows. */
public final class ChangelogEntryMapper {

  static final String ROLLBACK_DEFINED = "defined";
  static final String ROLLBACK_NONE = "none defined";

  private ChangelogEntryMapper() {
  }

  public static List<ChangelogEntryView> toEntries(List<NormalizedChangeset> changesets) {
    Objects.requireNonNull(changesets, "changesets are required");
    return changesets.stream().map(ChangelogEntryMapper::toEntry).toList();
  }

  private static ChangelogEntryView toEntry(NormalizedChangeset changeset) {
    return new ChangelogEntryView(
        changeset.executionIndex() + 1,
        changeset.key().path().toString(),
        changeset.key().author(),
        changeset.key().id(),
        String.join(",", changeset.contexts()),
        String.join(",", changeset.labels()),
        changeset.rollbackAvailable() ? ROLLBACK_DEFINED : ROLLBACK_NONE,
        changeset.changeType(),
        changeset.extensionChangeType()
    );
  }
}
