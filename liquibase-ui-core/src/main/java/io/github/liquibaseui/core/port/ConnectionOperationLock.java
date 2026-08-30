package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.ConnectionId;

public interface ConnectionOperationLock {

  <T> T withLock(ConnectionId connectionId, LockedOperation<T> operation);

  @FunctionalInterface
  interface LockedOperation<T> {

    T run();
  }
}
