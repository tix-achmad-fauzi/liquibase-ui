package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public class RollbackService {

  private final OperationPlanner operationPlanner;
  private final RollbackCandidateReader rollbackCandidateReader;
  private final RollbackPreviewGenerator rollbackPreviewGenerator;

  public RollbackService(
      OperationPlanner operationPlanner,
      RollbackCandidateReader rollbackCandidateReader,
      RollbackPreviewGenerator rollbackPreviewGenerator
  ) {
    this.operationPlanner = Objects.requireNonNull(operationPlanner, "operationPlanner is required");
    this.rollbackCandidateReader = Objects.requireNonNull(
        rollbackCandidateReader,
        "rollbackCandidateReader is required"
    );
    this.rollbackPreviewGenerator = Objects.requireNonNull(
        rollbackPreviewGenerator,
        "rollbackPreviewGenerator is required"
    );
  }

  public OperationPlan planByTag(ConnectionId connectionId, String tag) {
    String normalizedTag = normalized(tag, "tag");
    RollbackTarget target = RollbackTarget.byTag(normalizedTag);
    return plan(connectionId, target, OperationType.ROLLBACK_TAG);
  }

  public OperationPlan planByCount(ConnectionId connectionId, int count) {
    if (count < 1) {
      throw new IllegalArgumentException("count must be >= 1");
    }
    RollbackTarget target = RollbackTarget.byCount(count);
    return plan(connectionId, target, OperationType.ROLLBACK_COUNT);
  }

  public OperationPlan planByDate(ConnectionId connectionId, Instant dateUtc) {
    RollbackTarget target = RollbackTarget.byDate(Objects.requireNonNull(dateUtc, "dateUtc is required"));
    return plan(connectionId, target, OperationType.ROLLBACK_DATE);
  }

  private OperationPlan plan(ConnectionId connectionId, RollbackTarget target, OperationType operationType) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    List<RollbackCandidate> candidates = List.copyOf(rollbackCandidateReader.read(connectionId, target));
    RollbackCandidate missingRollback = candidates.stream()
        .filter(candidate -> !candidate.rollbackDefined())
        .findFirst()
        .orElse(null);
    if (missingRollback != null) {
      throw new CoreException(
          ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS,
          "Rollback is undefined for " + missingRollback.identifier()
      );
    }
    RollbackCandidate unsupportedRollback = candidates.stream()
        .filter(candidate -> !candidate.rollbackSupported())
        .findFirst()
        .orElse(null);
    if (unsupportedRollback != null) {
      throw new CoreException(
          ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS,
          "Rollback is unsupported for " + unsupportedRollback.identifier()
      );
    }
    String previewSql = rollbackPreviewGenerator.generate(connectionId, target);
    OperationPlan basePlan = switch (operationType) {
      case ROLLBACK_TAG -> operationPlanner.planRollbackByTag(connectionId, previewSql);
      case ROLLBACK_COUNT -> operationPlanner.planRollbackByCount(connectionId, previewSql);
      case ROLLBACK_DATE -> operationPlanner.planRollbackByDate(connectionId, previewSql);
      default -> throw new IllegalArgumentException("Unsupported rollback operation type: " + operationType);
    };
    return basePlan.withEligibleChangesetCount(candidates.size());
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }

  @FunctionalInterface
  public interface RollbackCandidateReader {
    List<RollbackCandidate> read(ConnectionId connectionId, RollbackTarget target);
  }

  @FunctionalInterface
  public interface RollbackPreviewGenerator {
    String generate(ConnectionId connectionId, RollbackTarget target);
  }

  public record RollbackCandidate(String identifier, boolean rollbackDefined, boolean rollbackSupported) {
    public RollbackCandidate {
      identifier = normalized(identifier, "identifier");
    }
  }

  public record RollbackTarget(RollbackSelector selector, String tag, Integer count, Instant dateUtc) {
    public RollbackTarget {
      Objects.requireNonNull(selector, "selector is required");
      if (selector == RollbackSelector.TAG && tag == null) {
        throw new IllegalArgumentException("tag is required for TAG rollback selector");
      }
      if (selector == RollbackSelector.COUNT && count == null) {
        throw new IllegalArgumentException("count is required for COUNT rollback selector");
      }
      if (selector == RollbackSelector.DATE && dateUtc == null) {
        throw new IllegalArgumentException("dateUtc is required for DATE rollback selector");
      }
    }

    public static RollbackTarget byTag(String tag) {
      return new RollbackTarget(RollbackSelector.TAG, normalized(tag, "tag"), null, null);
    }

    public static RollbackTarget byCount(int count) {
      if (count < 1) {
        throw new IllegalArgumentException("count must be >= 1");
      }
      return new RollbackTarget(RollbackSelector.COUNT, null, count, null);
    }

    public static RollbackTarget byDate(Instant dateUtc) {
      return new RollbackTarget(RollbackSelector.DATE, null, null, Objects.requireNonNull(dateUtc, "dateUtc is required"));
    }
  }

  public enum RollbackSelector {
    TAG,
    COUNT,
    DATE
  }
}
