package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class RollbackService {

  private final OperationPlanner operationPlanner;
  private final RollbackCandidateReader rollbackCandidateReader;
  private final RollbackPreviewGenerator rollbackPreviewGenerator;
  private final RollbackSqlReader rollbackSqlReader;

  /** Service without per-changeset SQL: {@link #scopeWithSql} then returns candidates with no SQL. */
  public RollbackService(
      OperationPlanner operationPlanner,
      RollbackCandidateReader rollbackCandidateReader,
      RollbackPreviewGenerator rollbackPreviewGenerator
  ) {
    this(operationPlanner, rollbackCandidateReader, rollbackPreviewGenerator, (connectionId, target) -> Map.of());
  }

  public RollbackService(
      OperationPlanner operationPlanner,
      RollbackCandidateReader rollbackCandidateReader,
      RollbackPreviewGenerator rollbackPreviewGenerator,
      RollbackSqlReader rollbackSqlReader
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
    this.rollbackSqlReader = Objects.requireNonNull(rollbackSqlReader, "rollbackSqlReader is required");
  }

  public OperationPlan planByTag(ConnectionId connectionId, String tag) {
    String normalizedTag = normalized(tag, "tag");
    return plan(connectionId, RollbackTarget.byTag(normalizedTag));
  }

  public OperationPlan planByCount(ConnectionId connectionId, int count) {
    if (count < 1) {
      throw new IllegalArgumentException("count must be >= 1");
    }
    return plan(connectionId, RollbackTarget.byCount(count));
  }

  public OperationPlan planByDate(ConnectionId connectionId, Instant dateUtc) {
    return plan(connectionId, RollbackTarget.byDate(Objects.requireNonNull(dateUtc, "dateUtc is required")));
  }

  /**
   * The applied changesets that {@code target} rolls back, newest first, each with whether its
   * rollback is defined and supported. Planning uses the same scope and refuses it when any entry
   * cannot be rolled back, so a host can show what blocks a rollback before previewing it.
   */
  public List<RollbackCandidate> scope(ConnectionId connectionId, RollbackTarget target) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(target, "target is required");
    return List.copyOf(rollbackCandidateReader.read(connectionId, target));
  }

  /**
   * {@link #scope} plus, for every candidate whose rollback is defined and supported, the redacted
   * SQL that rolling back that one changeset runs, or the error code when it could not be generated.
   * Candidates that are not defined or not supported never carry SQL, and the reader is not asked
   * when there are none to ask about. A failure is local to the row; if the reader fails as a whole,
   * every row it was asked about carries that failure. This is read-only information and does not
   * replace the preview before an execution.
   */
  public List<RollbackCandidateSql> scopeWithSql(ConnectionId connectionId, RollbackTarget target) {
    List<RollbackCandidate> candidates = scope(connectionId, target);
    boolean anyEligible = candidates.stream().anyMatch(RollbackService::eligible);
    Map<String, RollbackSqlResult> results = Map.of();
    ErrorCode readerFailure = null;
    if (anyEligible) {
      try {
        results = Map.copyOf(rollbackSqlReader.read(connectionId, target));
      } catch (CoreException failure) {
        readerFailure = failure.getCode();
      } catch (RuntimeException failure) {
        readerFailure = ErrorCode.UNEXPECTED_ENGINE_ERROR;
      }
    }
    List<RollbackCandidateSql> scope = new ArrayList<>();
    for (RollbackCandidate candidate : candidates) {
      if (!eligible(candidate)) {
        scope.add(RollbackCandidateSql.withoutSql(candidate));
        continue;
      }
      RollbackSqlResult result = results.get(candidate.identifier());
      if (readerFailure != null) {
        scope.add(RollbackCandidateSql.failed(candidate, readerFailure));
      } else if (result == null) {
        scope.add(RollbackCandidateSql.failed(candidate, ErrorCode.UNEXPECTED_ENGINE_ERROR));
      } else {
        scope.add(new RollbackCandidateSql(candidate, result.sql(), result.error()));
      }
    }
    return List.copyOf(scope);
  }

  private static boolean eligible(RollbackCandidate candidate) {
    return candidate.rollbackDefined() && candidate.rollbackSupported();
  }

  private OperationPlan plan(ConnectionId connectionId, RollbackTarget target) {
    List<RollbackCandidate> candidates = scope(connectionId, target);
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
    return operationPlanner.planRollback(connectionId, target, previewSql)
        .withEligibleChangesetCount(candidates.size());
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

  /**
   * Redacted rollback SQL per applied changeset in scope, keyed by candidate identifier. A changeset
   * whose SQL could not be generated is returned with its error instead of failing the whole read.
   */
  @FunctionalInterface
  public interface RollbackSqlReader {
    Map<String, RollbackSqlResult> read(ConnectionId connectionId, RollbackTarget target);
  }

  /** Exactly one of SQL (already redacted) or an error code. */
  public record RollbackSqlResult(Optional<String> sql, Optional<ErrorCode> error) {
    public RollbackSqlResult {
      Objects.requireNonNull(sql, "sql is required");
      Objects.requireNonNull(error, "error is required");
      if (sql.isPresent() == error.isPresent()) {
        throw new IllegalArgumentException("exactly one of sql or error is required");
      }
    }

    public static RollbackSqlResult ofSql(String sql) {
      return new RollbackSqlResult(Optional.of(Objects.requireNonNull(sql, "sql is required")), Optional.empty());
    }

    public static RollbackSqlResult ofError(ErrorCode error) {
      return new RollbackSqlResult(Optional.empty(), Optional.of(Objects.requireNonNull(error, "error is required")));
    }
  }

  /** A candidate with its rollback SQL, its error, or neither (not defined or not supported). */
  public record RollbackCandidateSql(RollbackCandidate candidate, Optional<String> sql, Optional<ErrorCode> error) {
    public RollbackCandidateSql {
      Objects.requireNonNull(candidate, "candidate is required");
      Objects.requireNonNull(sql, "sql is required");
      Objects.requireNonNull(error, "error is required");
      if (sql.isPresent() && error.isPresent()) {
        throw new IllegalArgumentException("sql and error are mutually exclusive");
      }
    }

    static RollbackCandidateSql withoutSql(RollbackCandidate candidate) {
      return new RollbackCandidateSql(candidate, Optional.empty(), Optional.empty());
    }

    static RollbackCandidateSql failed(RollbackCandidate candidate, ErrorCode error) {
      return new RollbackCandidateSql(candidate, Optional.empty(), Optional.of(error));
    }
  }

  public record RollbackCandidate(String identifier, boolean rollbackDefined, boolean rollbackSupported) {
    public RollbackCandidate {
      identifier = normalized(identifier, "identifier");
    }
  }
}
