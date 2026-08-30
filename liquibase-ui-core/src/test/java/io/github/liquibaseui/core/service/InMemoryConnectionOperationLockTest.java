package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class InMemoryConnectionOperationLockTest {

  @Test
  void withLock_whenTwoThreadsUseSameConnection_serializesExecution() throws Exception {
    InMemoryConnectionOperationLock lock = new InMemoryConnectionOperationLock();
    ConnectionId connectionId = ConnectionId.random();
    List<String> timeline = new CopyOnWriteArrayList<>();
    CountDownLatch firstEntered = new CountDownLatch(1);
    CountDownLatch done = new CountDownLatch(2);

    try (var executor = Executors.newFixedThreadPool(2)) {
      executor.submit(() -> {
        lock.withLock(connectionId, () -> {
          timeline.add("first-start");
          firstEntered.countDown();
          sleep(80);
          timeline.add("first-end");
          done.countDown();
          return null;
        });
      });
      assertThat(firstEntered.await(1, TimeUnit.SECONDS)).isTrue();
      executor.submit(() -> {
        lock.withLock(connectionId, () -> {
          timeline.add("second-start");
          timeline.add("second-end");
          done.countDown();
          return null;
        });
      });
      assertThat(done.await(2, TimeUnit.SECONDS)).isTrue();
    }

    assertThat(timeline).containsSubsequence("first-start", "first-end");
    assertThat(timeline.indexOf("second-start")).isGreaterThan(timeline.indexOf("first-end"));
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException interruptedException) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interruptedException);
    }
  }
}
