package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.ConnectionOperationLock;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public class InMemoryConnectionOperationLock implements ConnectionOperationLock {

  private final ConcurrentHashMap<ConnectionId, ReentrantLock> locks = new ConcurrentHashMap<>();

  @Override
  public <T> T withLock(ConnectionId connectionId, LockedOperation<T> operation) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(operation, "operation is required");

    ReentrantLock lock = locks.computeIfAbsent(connectionId, ignored -> new ReentrantLock());
    lock.lock();
    try {
      return operation.run();
    } finally {
      lock.unlock();
    }
  }
}
