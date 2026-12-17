package io.github.liquibaseui.core.domain.operation;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

public record OperationPlan(
    OperationId id,
    ConnectionId connectionId,
    OperationType type,
    String previewSql,
    Instant createdAt,
    Instant expiresAt,
    String fingerprint,
    boolean previewOpened,
    boolean protectedEnvironment,
    String trackingTableName,
    String lockTableName,
    String overrideReason,
    int eligibleChangesetCount,
    RollbackTarget rollbackTarget,
    String promotionTag
) {

  private static final long DEFAULT_TTL_SECONDS = 15 * 60;
  private static final Pattern PROMOTION_TAG = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._/-]{0,99}");

  public OperationPlan {
    Objects.requireNonNull(id, "operation id is required");
    Objects.requireNonNull(connectionId, "connection id is required");
    Objects.requireNonNull(type, "operation type is required");
    previewSql = normalizedSql(previewSql);
    Objects.requireNonNull(createdAt, "createdAt is required");
    Objects.requireNonNull(expiresAt, "expiresAt is required");
    if (expiresAt.isBefore(createdAt) || expiresAt.equals(createdAt)) {
      throw new IllegalArgumentException("expiresAt must be after createdAt");
    }
    fingerprint = normalizedValue(fingerprint, "fingerprint");
    trackingTableName = normalizedValue(trackingTableName, "trackingTableName");
    lockTableName = normalizedValue(lockTableName, "lockTableName");
    overrideReason = optionalNormalizedValue(overrideReason);
    if (eligibleChangesetCount < 0) {
      throw new IllegalArgumentException("eligibleChangesetCount must be >= 0");
    }
    if (rollbackTarget != null && rollbackTarget.selector().operationType() != type) {
      throw new IllegalArgumentException("rollback target " + rollbackTarget.selector() + " does not match type " + type);
    }
    promotionTag = optionalNormalizedValue(promotionTag);
    if (promotionTag != null && type != OperationType.DDL_PROMOTION) {
      throw new IllegalArgumentException("promotion tag is only allowed for DDL_PROMOTION, not " + type);
    }
  }

  /** Plan without a promotion tag. */
  public OperationPlan(
      OperationId id,
      ConnectionId connectionId,
      OperationType type,
      String previewSql,
      Instant createdAt,
      Instant expiresAt,
      String fingerprint,
      boolean previewOpened,
      boolean protectedEnvironment,
      String trackingTableName,
      String lockTableName,
      String overrideReason,
      int eligibleChangesetCount,
      RollbackTarget rollbackTarget
  ) {
    this(id, connectionId, type, previewSql, createdAt, expiresAt, fingerprint, previewOpened,
        protectedEnvironment, trackingTableName, lockTableName, overrideReason, eligibleChangesetCount,
        rollbackTarget, null);
  }

  /** Plan without a rollback target (every non-rollback type). */
  public OperationPlan(
      OperationId id,
      ConnectionId connectionId,
      OperationType type,
      String previewSql,
      Instant createdAt,
      Instant expiresAt,
      String fingerprint,
      boolean previewOpened,
      boolean protectedEnvironment,
      String trackingTableName,
      String lockTableName,
      String overrideReason,
      int eligibleChangesetCount
  ) {
    this(id, connectionId, type, previewSql, createdAt, expiresAt, fingerprint, previewOpened,
        protectedEnvironment, trackingTableName, lockTableName, overrideReason, eligibleChangesetCount, null);
  }

  public OperationPlan(
      OperationId id,
      ConnectionId connectionId,
      OperationType type,
      String previewSql,
      Instant createdAt
  ) {
    this(
        id,
        connectionId,
        type,
        previewSql,
        createdAt,
        createdAt.plusSeconds(DEFAULT_TTL_SECONDS),
        OperationFingerprint.fromCore(id, connectionId, type, previewSql, createdAt).value(),
        false,
        false,
        type.trackingTable(),
        type.lockTable(),
        null,
        0
    );
  }

  /**
   * Whether {@code tag} may be used for a promotion: blank (the automatic tag), or after trimming 1-100
   * letters, digits, {@code . _ / -} starting with a letter or digit.
   */
  public static boolean isValidPromotionTag(String tag) {
    return tag == null || tag.isBlank() || PROMOTION_TAG.matcher(tag.trim()).matches();
  }

  public boolean expiredAt(Instant now) {
    Objects.requireNonNull(now, "now is required");
    return !expiresAt.isAfter(now);
  }

  public OperationPlan withEligibleChangesetCount(int value) {
    return new OperationPlan(
        id,
        connectionId,
        type,
        previewSql,
        createdAt,
        expiresAt,
        fingerprint,
        previewOpened,
        protectedEnvironment,
        trackingTableName,
        lockTableName,
        overrideReason,
        value,
        rollbackTarget,
        promotionTag
    );
  }

  /** A copy carrying {@code tag}. The fingerprint is not recomputed; the planner does that. */
  public OperationPlan withPromotionTag(String tag) {
    return new OperationPlan(
        id,
        connectionId,
        type,
        previewSql,
        createdAt,
        expiresAt,
        fingerprint,
        previewOpened,
        protectedEnvironment,
        trackingTableName,
        lockTableName,
        overrideReason,
        eligibleChangesetCount,
        rollbackTarget,
        tag
    );
  }

  public Optional<RollbackTarget> rollbackTargetOptional() {
    return Optional.ofNullable(rollbackTarget);
  }

  private static String normalizedSql(String value) {
    Objects.requireNonNull(value, "preview SQL is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException("preview SQL must not be empty");
    }
    return normalized;
  }

  private static String normalizedValue(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }

  private static String optionalNormalizedValue(String value) {
    if (value == null) {
      return null;
    }
    String normalized = value.trim();
    return normalized.isEmpty() ? null : normalized;
  }
}
