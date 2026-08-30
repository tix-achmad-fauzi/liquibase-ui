package io.github.liquibaseui.core.domain.operation;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record PromotionGateResult(
    boolean allowed,
    boolean overrideApplied,
    String blockingReason,
    int eligibleCount,
    List<ChangesetKey> eligibleChangesets,
    List<ChangesetKey> blockedChangesets,
    Map<ChangesetKey, String> evidence
) {

  public PromotionGateResult {
    if (eligibleCount < 0) {
      throw new IllegalArgumentException("eligibleCount must be >= 0");
    }
    if (allowed && blockingReason != null) {
      throw new IllegalArgumentException("blockingReason must be null when gate allows execution");
    }
    if (!allowed && (blockingReason == null || blockingReason.isBlank())) {
      throw new IllegalArgumentException("blockingReason is required when gate blocks execution");
    }
    eligibleChangesets = List.copyOf(Objects.requireNonNull(eligibleChangesets, "eligibleChangesets are required"));
    blockedChangesets = List.copyOf(Objects.requireNonNull(blockedChangesets, "blockedChangesets are required"));
    evidence = Map.copyOf(Objects.requireNonNull(evidence, "evidence is required"));
  }

  public static PromotionGateResult allow(List<ChangesetKey> eligible, Map<ChangesetKey, String> evidence) {
    return new PromotionGateResult(
        true,
        false,
        null,
        eligible.size(),
        eligible,
        List.of(),
        evidence
    );
  }

  public static PromotionGateResult block(
      String reason,
      List<ChangesetKey> eligible,
      List<ChangesetKey> blocked,
      Map<ChangesetKey, String> evidence
  ) {
    return new PromotionGateResult(
        false,
        false,
        reason,
        eligible.size(),
        eligible,
        blocked,
        evidence
    );
  }
}
