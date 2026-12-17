package io.github.liquibaseui.app.view.promote;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.GateBlockCode;
import io.github.liquibaseui.core.domain.operation.PromotionGateResult;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Turns a promotion-gate result into the rows of mockup 3, in changelog order. Vaadin-free: the
 * decision is {@code PromotionGateService}'s; this only says, per changeset, which badge and which
 * evidence line to show.
 */
final class GateRows {

  /** The badge of one row. */
  enum Kind {
    ALREADY_THERE,
    PROMOTABLE,
    NOT_IN_PREDECESSOR,
    CHECKSUM_DRIFT,
    TARGET_DRIFT,
    BLOCKED
  }

  /** One row: the badge and an i18n evidence key with its arguments. */
  record GateRow(int order, NormalizedChangeset changeset, Kind kind, String evidenceKey, List<String> evidenceArgs) {

    GateRow {
      Objects.requireNonNull(changeset, "changeset is required");
      Objects.requireNonNull(kind, "kind is required");
      Objects.requireNonNull(evidenceKey, "evidenceKey is required");
      evidenceArgs = List.copyOf(evidenceArgs);
    }
  }

  /** What the rows are built from. {@code gate} is empty when the predecessor could not be read. */
  record Input(
      List<NormalizedChangeset> changesets,
      List<ChangesetStatus> targetStatuses,
      List<ChangesetStatus> predecessorStatuses,
      Optional<PromotionGateResult> gate,
      String targetName,
      Optional<String> predecessorName
  ) {
  }

  private GateRows() {
  }

  /** The code of a blocked gate ({@code CODE:path:author:id}, as the gate service formats it). */
  static Optional<GateBlockCode> blockCode(PromotionGateResult gate) {
    if (gate.allowed() || gate.blockingReason() == null) {
      return Optional.empty();
    }
    String reason = gate.blockingReason();
    int separator = reason.indexOf(':');
    try {
      return Optional.of(GateBlockCode.valueOf(separator < 0 ? reason : reason.substring(0, separator)));
    } catch (IllegalArgumentException unknown) {
      return Optional.empty();
    }
  }

  /** True when an override can open the gate: a gap or checksum drift against the predecessor. */
  static boolean overridable(PromotionGateResult gate) {
    return blockCode(gate)
        .map(code -> code == GateBlockCode.GAP || code == GateBlockCode.CHECKSUM_DRIFT)
        .orElse(false);
  }

  static List<GateRow> rows(Input input) {
    Map<ChangesetKey, Checksum> onTarget = deployed(input.targetStatuses());
    Map<ChangesetKey, Checksum> onPredecessor = deployed(input.predecessorStatuses());
    String predecessor = input.predecessorName().orElse("");
    Set<ChangesetKey> eligible = input.gate().map(gate -> Set.copyOf(gate.eligibleChangesets())).orElse(Set.of());
    Optional<GateBlockCode> code = input.gate().flatMap(GateRows::blockCode);
    Optional<ChangesetKey> boundary = input.gate().filter(gate -> !gate.allowed())
        .flatMap(gate -> gate.evidence().keySet().stream().findFirst());
    String boundaryId = boundary.map(ChangesetKey::id).orElse("");

    List<GateRow> rows = new ArrayList<>();
    int order = 0;
    for (NormalizedChangeset changeset : input.changesets()) {
      order++;
      ChangesetKey key = changeset.key();
      Checksum target = onTarget.get(key);
      if (target != null && target.equals(changeset.checksum())) {
        rows.add(row(order, changeset, Kind.ALREADY_THERE, "promote.row.alreadyThere", input.targetName()));
      } else if (target != null) {
        rows.add(row(order, changeset, Kind.TARGET_DRIFT, "promote.row.targetDrift",
            changeset.checksum().value(), target.value(), input.targetName()));
      } else if (input.gate().isEmpty()) {
        rows.add(row(order, changeset, Kind.BLOCKED, "promote.row.predecessorUnreadable", predecessor));
      } else if (eligible.contains(key)) {
        rows.add(promotable(order, changeset, input));
      } else if (boundary.filter(key::equals).isPresent() && code.orElse(null) == GateBlockCode.GAP) {
        rows.add(row(order, changeset, Kind.NOT_IN_PREDECESSOR, "promote.row.notInPredecessor", predecessor));
      } else if (boundary.filter(key::equals).isPresent() && code.orElse(null) == GateBlockCode.CHECKSUM_DRIFT) {
        Checksum recorded = onPredecessor.get(key);
        rows.add(row(order, changeset, Kind.CHECKSUM_DRIFT, "promote.row.checksumDrift",
            changeset.checksum().value(), recorded == null ? "—" : recorded.value(), predecessor));
      } else if (code.orElse(null) == GateBlockCode.TARGET_CHECKSUM_DRIFT) {
        rows.add(row(order, changeset, Kind.BLOCKED, "promote.row.blockedByTargetDrift", boundaryId, input.targetName()));
      } else {
        rows.add(row(order, changeset, Kind.BLOCKED, "promote.row.blockedByGap", boundaryId));
      }
    }
    return List.copyOf(rows);
  }

  private static GateRow promotable(int order, NormalizedChangeset changeset, Input input) {
    PromotionGateResult gate = input.gate().orElseThrow();
    if (gate.overrideApplied()) {
      return row(order, changeset, Kind.PROMOTABLE, "promote.row.override");
    }
    if (input.predecessorName().isEmpty()) {
      return row(order, changeset, Kind.PROMOTABLE, "promote.row.lowestRank", input.targetName());
    }
    return row(order, changeset, Kind.PROMOTABLE, "promote.row.promotable", input.predecessorName().get());
  }

  private static GateRow row(int order, NormalizedChangeset changeset, Kind kind, String key, String... args) {
    return new GateRow(order, changeset, kind, key, List.of(args));
  }

  /** Applied changesets only: a PENDING status is never evidence of deployment. */
  private static Map<ChangesetKey, Checksum> deployed(List<ChangesetStatus> statuses) {
    Map<ChangesetKey, Checksum> byKey = new LinkedHashMap<>();
    for (ChangesetStatus status : statuses) {
      if (status.deployed()) {
        byKey.put(status.key(), status.checksum());
      }
    }
    return byKey;
  }
}
