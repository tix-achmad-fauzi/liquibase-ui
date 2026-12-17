package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.GateBlockCode;
import io.github.liquibaseui.core.domain.operation.PromotionGateResult;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class PromotionGateService {

  public PromotionGateResult evaluate(
      List<NormalizedChangeset> currentChangesets,
      List<DatabaseStateReader.ChangesetStatus> predecessorStatuses,
      List<DatabaseStateReader.ChangesetStatus> targetStatuses,
      boolean lowestRankTarget,
      boolean overrideRequested,
      String overrideReason
  ) {
    Objects.requireNonNull(currentChangesets, "currentChangesets are required");
    Objects.requireNonNull(predecessorStatuses, "predecessorStatuses are required");
    Objects.requireNonNull(targetStatuses, "targetStatuses are required");

    Map<ChangesetKey, Checksum> predecessorByKey = toChecksumMap(predecessorStatuses);
    Map<ChangesetKey, Checksum> targetByKey = toChecksumMap(targetStatuses);
    Map<ChangesetKey, String> evidence = new LinkedHashMap<>();

    String targetDriftReason = targetDriftReason(currentChangesets, targetByKey, evidence);
    if (targetDriftReason != null) {
      return PromotionGateResult.block(
          targetDriftReason,
          List.of(),
          currentChangesets.stream().map(NormalizedChangeset::key).toList(),
          evidence
      );
    }

    if (lowestRankTarget) {
      List<ChangesetKey> eligible = currentChangesets.stream()
          .filter(value -> !isAlreadyDeployedOnTarget(value.key(), value.checksum(), targetByKey))
          .map(NormalizedChangeset::key)
          .toList();
      return PromotionGateResult.allow(eligible, evidence);
    }

    int boundary = 0;
    String blockingReason = null;
    for (NormalizedChangeset changeset : currentChangesets) {
      Checksum predecessorChecksum = predecessorByKey.get(changeset.key());
      if (predecessorChecksum == null) {
        blockingReason = reason(GateBlockCode.GAP, changeset.key());
        evidence.put(changeset.key(), "Missing in predecessor");
        break;
      }
      if (!predecessorChecksum.equals(changeset.checksum())) {
        blockingReason = reason(GateBlockCode.CHECKSUM_DRIFT, changeset.key());
        evidence.put(changeset.key(), "Checksum mismatch against predecessor");
        break;
      }
      boundary++;
    }

    List<NormalizedChangeset> eligiblePrefix = currentChangesets.subList(0, boundary);
    List<ChangesetKey> eligiblePendingOnTarget = eligiblePrefix.stream()
        .filter(value -> !isAlreadyDeployedOnTarget(value.key(), value.checksum(), targetByKey))
        .map(NormalizedChangeset::key)
        .toList();

    if (blockingReason == null) {
      return PromotionGateResult.allow(eligiblePendingOnTarget, evidence);
    }

    if (overrideRequested) {
      validateOverrideReason(overrideReason);
      List<ChangesetKey> overrideEligible = currentChangesets.stream()
          .filter(value -> !isAlreadyDeployedOnTarget(value.key(), value.checksum(), targetByKey))
          .map(NormalizedChangeset::key)
          .toList();
      return new PromotionGateResult(
          true,
          true,
          null,
          overrideEligible.size(),
          overrideEligible,
          List.of(),
          evidence
      );
    }

    List<ChangesetKey> blocked = currentChangesets.subList(boundary, currentChangesets.size())
        .stream()
        .map(NormalizedChangeset::key)
        .toList();
    return PromotionGateResult.block(blockingReason, eligiblePendingOnTarget, blocked, evidence);
  }

  private static String targetDriftReason(
      List<NormalizedChangeset> currentChangesets,
      Map<ChangesetKey, Checksum> targetByKey,
      Map<ChangesetKey, String> evidence
  ) {
    for (NormalizedChangeset changeset : currentChangesets) {
      Checksum targetChecksum = targetByKey.get(changeset.key());
      if (targetChecksum != null && !targetChecksum.equals(changeset.checksum())) {
        evidence.put(changeset.key(), "Checksum drift already present on target");
        return reason(GateBlockCode.TARGET_CHECKSUM_DRIFT, changeset.key());
      }
    }
    return null;
  }

  private static void validateOverrideReason(String overrideReason) {
    if (overrideReason == null) {
      throw new IllegalArgumentException("overrideReason is required");
    }
    String normalized = overrideReason.trim();
    if (normalized.length() < 20 || normalized.length() > 1000) {
      throw new IllegalArgumentException("overrideReason must be between 20 and 1000 characters");
    }
  }

  private static boolean isAlreadyDeployedOnTarget(
      ChangesetKey key,
      Checksum checksum,
      Map<ChangesetKey, Checksum> targetByKey
  ) {
    Checksum targetChecksum = targetByKey.get(key);
    return targetChecksum != null && targetChecksum.equals(checksum);
  }

  private static Map<ChangesetKey, Checksum> toChecksumMap(List<DatabaseStateReader.ChangesetStatus> status) {
    Map<ChangesetKey, Checksum> byKey = new LinkedHashMap<>();
    for (DatabaseStateReader.ChangesetStatus item : status) {
      // A PENDING entry is in the changelog but not applied: never evidence of deployment.
      if (item.deployed()) {
        byKey.put(item.key(), item.checksum());
      }
    }
    return byKey;
  }

  private static String reason(GateBlockCode code, ChangesetKey key) {
    return code.name() + ":" + key.path() + ":" + key.author() + ":" + key.id();
  }
}
