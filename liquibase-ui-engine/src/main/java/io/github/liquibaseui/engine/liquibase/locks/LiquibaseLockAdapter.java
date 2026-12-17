package io.github.liquibaseui.engine.liquibase.locks;

import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.service.LockService;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseCommandRunner;
import java.util.List;
import java.util.Objects;
import liquibase.command.CommandScope;
import liquibase.command.core.ReleaseLocksCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.lockservice.DatabaseChangeLogLock;
import liquibase.lockservice.LockServiceFactory;

/**
 * Changelog lock inspection and release through Liquibase (docs/v7/TECH.md §9.3): its
 * {@code LockService} lists locks and the {@code release-locks} command clears them. Both the DDL
 * ({@code DATABASECHANGELOGLOCK}) and DML ({@code DATABASECHANGELOGLOCK_DML}) lock tables are
 * covered. No changelog is needed, so a stuck lock can be cleared even when the changelog is broken.
 */
public class LiquibaseLockAdapter implements LockService.LockInspector, LockService.LockReleaser {

  private static final List<OperationType> LOCK_SCOPES = List.of(OperationType.DDL_UPDATE, OperationType.DML_UPDATE);

  private final LiquibaseCommandRunner runner;

  public LiquibaseLockAdapter(LiquibaseCommandRunner runner) {
    this.runner = Objects.requireNonNull(runner, "runner is required");
  }

  /** The DDL lock if held, otherwise the DML lock if held, otherwise unlocked. */
  @Override
  public LockService.LockInfo inspect(ConnectionId connectionId) {
    for (OperationType scope : LOCK_SCOPES) {
      LockService.LockInfo info = inspect(connectionId, scope);
      if (info.locked()) {
        return info;
      }
    }
    return new LockService.LockInfo(false, null, null);
  }

  /** Releases every held changelog lock; true when none is held afterwards. */
  @Override
  public boolean release(ConnectionId connectionId) {
    for (OperationType scope : LOCK_SCOPES) {
      if (inspect(connectionId, scope).locked()) {
        runner.runWithoutChangelog(connectionId, scope, scope.trackingTable(), scope.lockTable(), operation -> {
          new CommandScope(ReleaseLocksCommandStep.COMMAND_NAME)
              .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, operation.database())
              .execute();
          return null;
        });
      }
    }
    return !inspect(connectionId).locked();
  }

  private LockService.LockInfo inspect(ConnectionId connectionId, OperationType scope) {
    return runner.runWithoutChangelog(connectionId, scope, scope.trackingTable(), scope.lockTable(), operation -> {
      DatabaseChangeLogLock[] locks = LockServiceFactory.getInstance().getLockService(operation.database()).listLocks();
      if (locks.length == 0) {
        return new LockService.LockInfo(false, null, null);
      }
      DatabaseChangeLogLock lock = locks[0];
      return new LockService.LockInfo(
          true,
          lock.getLockedBy(),
          lock.getLockGranted() == null ? null : lock.getLockGranted().toInstant()
      );
    });
  }
}
