package io.github.liquibaseui.engine.runtime;

import java.util.concurrent.locks.ReentrantReadWriteLock;
import liquibase.changelog.ChangeLogHistoryServiceFactory;
import liquibase.lockservice.LockServiceFactory;

/**
 * Keeps Liquibase's process-wide per-{@code Database} caches from growing without bound on a
 * long-running server.
 *
 * <p>{@link LockServiceFactory} and {@link ChangeLogHistoryServiceFactory} keep one service per
 * {@code Database} until {@code resetAll()}; {@code Database.close()} does not release them, so every
 * operation would leak its database, lock service and cached history. {@code resetAll()} is unsafe
 * while another operation runs (it resets that operation's lock state). Operations therefore hold a
 * shared gate; the operation that finishes while no other is in flight takes the gate exclusively
 * without waiting and resets both factories.
 */
final class LiquibaseServiceCaches {

  private static final ReentrantReadWriteLock GATE = new ReentrantReadWriteLock();

  private LiquibaseServiceCaches() {
  }

  static void enter() {
    GATE.readLock().lock();
  }

  /** Leaves the gate and, when no other operation is in flight, clears the factories. */
  static void exit() {
    GATE.readLock().unlock();
    if (GATE.writeLock().tryLock()) {
      try {
        LockServiceFactory.getInstance().resetAll();
        ChangeLogHistoryServiceFactory.getInstance().resetAll();
      } finally {
        GATE.writeLock().unlock();
      }
    }
  }
}
