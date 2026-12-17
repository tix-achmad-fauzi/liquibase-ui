package io.github.liquibaseui.core.domain.operation;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;

public record OperationFingerprint(String value) {

  public OperationFingerprint {
    Objects.requireNonNull(value, "fingerprint is required");
    value = value.trim();
    if (value.isEmpty()) {
      throw new IllegalArgumentException("fingerprint must not be empty");
    }
  }

  public static OperationFingerprint fromCore(
      OperationId operationId,
      ConnectionId connectionId,
      OperationType type,
      String previewSql,
      Instant createdAt
  ) {
    return fromCore(operationId, connectionId, type, previewSql, createdAt, null);
  }

  /** Includes the rollback target, so a plan cannot be executed against a different target. */
  public static OperationFingerprint fromCore(
      OperationId operationId,
      ConnectionId connectionId,
      OperationType type,
      String previewSql,
      Instant createdAt,
      RollbackTarget rollbackTarget
  ) {
    return fromCore(operationId, connectionId, type, previewSql, createdAt, rollbackTarget, null);
  }

  /** Also includes the promotion tag, so changing the tag makes a previewed plan stale. */
  public static OperationFingerprint fromCore(
      OperationId operationId,
      ConnectionId connectionId,
      OperationType type,
      String previewSql,
      Instant createdAt,
      RollbackTarget rollbackTarget,
      String promotionTag
  ) {
    Objects.requireNonNull(operationId, "operationId is required");
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(type, "type is required");
    Objects.requireNonNull(previewSql, "previewSql is required");
    Objects.requireNonNull(createdAt, "createdAt is required");

    String payload = String.join("|",
        operationId.value().toString(),
        connectionId.value().toString(),
        type.name(),
        previewSql.trim(),
        createdAt.toString()
    ) + (rollbackTarget == null ? "" : "|" + rollbackTarget.canonical())
        + (promotionTag == null ? "" : "|TAG:" + promotionTag);
    return new OperationFingerprint(sha256(payload));
  }

  private static String sha256(String payload) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(bytes);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 algorithm unavailable", exception);
    }
  }
}
