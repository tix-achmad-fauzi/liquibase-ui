package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.overview.MatrixCell;
import io.github.liquibaseui.core.domain.overview.MatrixRow;
import io.github.liquibaseui.core.domain.overview.MatrixSnapshot;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public class OverviewService {

  private final ClockPort clockPort;

  public OverviewService(ClockPort clockPort) {
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
  }

  public MatrixSnapshot snapshot(
      String logicalDatabaseId,
      List<NormalizedChangeset> orderedChangesets,
      List<Environment> environments,
      Map<EnvironmentId, List<DatabaseStateReader.ChangesetStatus>> liveStatusesByEnvironment,
      Map<EnvironmentId, Set<ChangesetKey>> blockedByGateByEnvironment,
      Map<EnvironmentId, Set<ChangesetKey>> failedByEnvironment
  ) {
    Objects.requireNonNull(logicalDatabaseId, "logicalDatabaseId is required");
    Objects.requireNonNull(orderedChangesets, "orderedChangesets are required");
    Objects.requireNonNull(environments, "environments are required");
    Objects.requireNonNull(liveStatusesByEnvironment, "liveStatusesByEnvironment is required");
    Objects.requireNonNull(blockedByGateByEnvironment, "blockedByGateByEnvironment is required");
    Objects.requireNonNull(failedByEnvironment, "failedByEnvironment is required");

    List<Environment> orderedEnvironments = environments.stream()
        .sorted((left, right) -> Integer.compare(left.rank().value(), right.rank().value()))
        .toList();

    Map<EnvironmentId, Map<ChangesetKey, DatabaseStateReader.ChangesetStatus>> statusByEnvByKey = new HashMap<>();
    for (Map.Entry<EnvironmentId, List<DatabaseStateReader.ChangesetStatus>> entry : liveStatusesByEnvironment.entrySet()) {
      // Only applied changesets count as deployed; PENDING entries come from the changelog.
      statusByEnvByKey.put(entry.getKey(), entry.getValue().stream()
          .filter(DatabaseStateReader.ChangesetStatus::deployed)
          .collect(Collectors.toMap(DatabaseStateReader.ChangesetStatus::key, value -> value, (a, b) -> b)));
    }

    List<MatrixRow> rows = orderedChangesets.stream().map(changeset -> {
      Map<String, MatrixCell> cells = new LinkedHashMap<>();
      for (Environment environment : orderedEnvironments) {
        MatrixCell cell = computeCell(
            changeset,
            statusByEnvByKey.get(environment.id()),
            blockedByGateByEnvironment.getOrDefault(environment.id(), Set.of()),
            failedByEnvironment.getOrDefault(environment.id(), Set.of())
        );
        cells.put(environment.name(), cell);
      }
      return new MatrixRow(changeset.executionIndex(), changeset.key(), cells);
    }).toList();

    return new MatrixSnapshot(logicalDatabaseId, clockPort.now(), rows);
  }

  private static MatrixCell computeCell(
      NormalizedChangeset changeset,
      Map<ChangesetKey, DatabaseStateReader.ChangesetStatus> statusByKey,
      Set<ChangesetKey> blockedByGate,
      Set<ChangesetKey> failedChangesets
  ) {
    if (statusByKey == null) {
      return new MatrixCell("UNAVAILABLE", "Connection unavailable");
    }

    DatabaseStateReader.ChangesetStatus liveStatus = statusByKey.get(changeset.key());
    Set<String> flags = new HashSet<>();
    if (liveStatus != null) {
      flags.add("DEPLOYED");
      Checksum checksum = liveStatus.checksum();
      if (checksum != null && !checksum.equals(changeset.checksum())) {
        flags.add("CHECKSUM_DRIFT");
      }
    } else {
      flags.add("PENDING");
    }
    if (blockedByGate.contains(changeset.key())) {
      flags.add("BLOCKED_BY_GATE");
    }
    if (failedChangesets.contains(changeset.key())) {
      flags.add("FAILED");
    }

    String chosen = choosePrecedence(flags);
    return new MatrixCell(chosen, "State: " + chosen);
  }

  private static String choosePrecedence(Set<String> flags) {
    if (flags.contains("CHECKSUM_DRIFT")) {
      return ChangesetState.CHECKSUM_DRIFT.name();
    }
    if (flags.contains("DEPLOYED")) {
      return ChangesetState.DEPLOYED.name();
    }
    if (flags.contains("BLOCKED_BY_GATE")) {
      return ChangesetState.BLOCKED_BY_GATE.name();
    }
    if (flags.contains("FAILED")) {
      return ChangesetState.FAILED.name();
    }
    if (flags.contains("PENDING")) {
      return ChangesetState.PENDING.name();
    }
    return ChangesetState.NOT_DEPLOYED.name();
  }
}
