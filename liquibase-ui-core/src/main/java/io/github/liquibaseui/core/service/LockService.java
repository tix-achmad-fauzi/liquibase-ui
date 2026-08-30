package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.time.Instant;
import java.util.Objects;

public class LockService {

  private final LockInspector lockInspector;
  private final LockReleaser lockReleaser;

  public LockService(LockInspector lockInspector, LockReleaser lockReleaser) {
    this.lockInspector = Objects.requireNonNull(lockInspector, "lockInspector is required");
    this.lockReleaser = Objects.requireNonNull(lockReleaser, "lockReleaser is required");
  }

  public LockInfo inspect(ConnectionId connectionId) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    return lockInspector.inspect(connectionId);
  }

  public void release(ConnectionId connectionId, boolean protectedEnvironment, boolean userConfirmedProtectedAction) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    if (protectedEnvironment && !userConfirmedProtectedAction) {
      throw new CoreException(
          ErrorCode.GATE_OVERRIDE_REQUIRED,
          "Protected environments require explicit confirmation before lock release"
      );
    }
    LockInfo lockInfo = inspect(connectionId);
    if (!lockInfo.locked()) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "No active lock is present for this connection");
    }
    boolean released = lockReleaser.release(connectionId);
    if (!released) {
      throw new CoreException(ErrorCode.LOCKED, "Lock release did not complete");
    }
  }

  @FunctionalInterface
  public interface LockInspector {
    LockInfo inspect(ConnectionId connectionId);
  }

  @FunctionalInterface
  public interface LockReleaser {
    boolean release(ConnectionId connectionId);
  }

  public record LockInfo(
      boolean locked,
      String lockedBy,
      Instant lockedAt
  ) {
  }
}
