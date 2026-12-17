package io.github.liquibaseui.app.service;

import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * One lock per master changelog, shared by every service that edits a master, so authoring and
 * deletion of the same master never interleave (docs/v12/PLAN.md, Assumption 7). Single server
 * node.
 */
@Component
public class MasterChangelogLocks {

  private final ConcurrentHashMap<Path, ReentrantLock> locks = new ConcurrentHashMap<>();

  /**
   * Runs {@code action} while holding the lock of {@code master}. Reentrant for the calling thread.
   *
   * @param master the master's real path; the same file under another spelling is another lock
   */
  public <T> T withLock(Path master, Supplier<T> action) {
    Objects.requireNonNull(master, "master is required");
    Objects.requireNonNull(action, "action is required");
    ReentrantLock lock = locks.computeIfAbsent(master, key -> new ReentrantLock());
    lock.lock();
    try {
      return action.get();
    } finally {
      lock.unlock();
    }
  }
}
