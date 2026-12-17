package io.github.liquibaseui.app.view.locks;

import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.service.LockService;
import io.github.liquibaseui.core.service.LockService.LockInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Inspects the Liquibase changelog locks (DDL and DML) of each connection through
 * {@link LockService}, which reads them with Liquibase's lock service, never by SQL. A connection
 * that cannot be inspected (locked vault, unreachable database, …) becomes an unavailable row with
 * its error code instead of failing the whole screen. Blocking: call {@link #load} from a
 * {@code BackgroundTasks} lambda.
 */
final class LockLoader {

  private final LockService lockService;

  LockLoader(LockService lockService) {
    this.lockService = Objects.requireNonNull(lockService, "lockService is required");
  }

  /** One connection's lock state; {@code lock} is null when it could not be inspected. */
  record Row(DatabaseConnection connection, boolean protectedEnvironment, LockInfo lock, ErrorCode error) {

    Row {
      Objects.requireNonNull(connection, "connection is required");
      if ((lock == null) == (error == null)) {
        throw new IllegalArgumentException("exactly one of lock and error is required");
      }
    }

    boolean locked() {
      return lock != null && lock.locked();
    }
  }

  /** A connection to inspect and whether its environment is protected. */
  record Target(DatabaseConnection connection, boolean protectedEnvironment) {
  }

  List<Row> load(List<Target> targets) {
    List<Row> rows = new ArrayList<>(targets.size());
    for (Target target : targets) {
      try {
        rows.add(new Row(target.connection(), target.protectedEnvironment(),
            lockService.inspect(target.connection().id()), null));
      } catch (CoreException exception) {
        rows.add(new Row(target.connection(), target.protectedEnvironment(), null, exception.getCode()));
      }
    }
    return List.copyOf(rows);
  }
}
