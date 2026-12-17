package io.github.liquibaseui.core.domain.operation;

import java.time.Instant;
import java.util.Objects;

/**
 * What a rollback goes back to: a tag, a number of changesets, or a point in time (UTC). Carried
 * on the {@link OperationPlan} and in its fingerprint, so execution rolls back exactly what was
 * previewed.
 */
public record RollbackTarget(Selector selector, String tag, Integer count, Instant dateUtc) {

  public enum Selector {
    TAG(OperationType.ROLLBACK_TAG),
    COUNT(OperationType.ROLLBACK_COUNT),
    DATE(OperationType.ROLLBACK_DATE);

    private final OperationType operationType;

    Selector(OperationType operationType) {
      this.operationType = operationType;
    }

    public OperationType operationType() {
      return operationType;
    }
  }

  public RollbackTarget {
    Objects.requireNonNull(selector, "selector is required");
    if (selector == Selector.TAG && (tag == null || tag.isBlank())) {
      throw new IllegalArgumentException("tag is required for TAG rollback selector");
    }
    if (selector == Selector.COUNT && (count == null || count < 1)) {
      throw new IllegalArgumentException("count >= 1 is required for COUNT rollback selector");
    }
    if (selector == Selector.DATE && dateUtc == null) {
      throw new IllegalArgumentException("dateUtc is required for DATE rollback selector");
    }
  }

  public static RollbackTarget byTag(String tag) {
    Objects.requireNonNull(tag, "tag is required");
    return new RollbackTarget(Selector.TAG, tag.trim(), null, null);
  }

  public static RollbackTarget byCount(int count) {
    if (count < 1) {
      throw new IllegalArgumentException("count must be >= 1");
    }
    return new RollbackTarget(Selector.COUNT, null, count, null);
  }

  public static RollbackTarget byDate(Instant dateUtc) {
    return new RollbackTarget(Selector.DATE, null, null, Objects.requireNonNull(dateUtc, "dateUtc is required"));
  }

  /** Stable text form used in the plan fingerprint. */
  public String canonical() {
    return switch (selector) {
      case TAG -> "TAG:" + tag;
      case COUNT -> "COUNT:" + count;
      case DATE -> "DATE:" + dateUtc;
    };
  }
}
