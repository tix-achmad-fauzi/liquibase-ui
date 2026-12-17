package io.github.liquibaseui.app.view.changelogs;

import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * One changelog stream of a logical database as the Changelogs screen shows it: the DDL stream
 * (promotion-gated) or the DML stream (free-running). Either it validated and lists its changesets,
 * or {@code failure} says why it cannot be read; a DML stream may also be absent from the project.
 *
 * @param root      the root changelog, relative to the project; empty when the project has none
 * @param failure   the typed reason the changelog cannot be read; never raw parser text
 */
record ChangelogStream(
    Kind kind,
    Optional<Path> root,
    Optional<ErrorCode> failure,
    List<NormalizedChangeset> changesets
) {

  /** Which stream: its tracking table and whether promotion gating applies. */
  enum Kind {
    DDL(ChangelogRoots.DDL_TRACKING_TABLE, true),
    DML(ChangelogRoots.DML_TRACKING_TABLE, false);

    private final String trackingTable;
    private final boolean gated;

    Kind(String trackingTable, boolean gated) {
      this.trackingTable = trackingTable;
      this.gated = gated;
    }

    String trackingTable() {
      return trackingTable;
    }

    boolean gated() {
      return gated;
    }

    String id() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  ChangelogStream {
    Objects.requireNonNull(kind, "kind is required");
    Objects.requireNonNull(root, "root is required");
    Objects.requireNonNull(failure, "failure is required");
    changesets = List.copyOf(changesets);
  }

  static ChangelogStream absent(Kind kind) {
    return new ChangelogStream(kind, Optional.empty(), Optional.empty(), List.of());
  }

  static ChangelogStream failed(Kind kind, Path root, ErrorCode failure) {
    return new ChangelogStream(kind, Optional.of(root), Optional.of(failure), List.of());
  }

  static ChangelogStream valid(Kind kind, Path root, List<NormalizedChangeset> changesets) {
    return new ChangelogStream(kind, Optional.of(root), Optional.empty(), changesets);
  }

  boolean valid() {
    return root.isPresent() && failure.isEmpty();
  }
}
