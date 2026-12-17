package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;

class MasterChangelogLocksTest {

  private static final Path DDL = Path.of("/project/ddl/db.changelog-master.yaml");
  private static final Path DML = Path.of("/project/dml/db.changelog-master.yaml");

  private final MasterChangelogLocks locks = new MasterChangelogLocks();

  @Test
  void withLock_whenSameMasterIsHeld_secondCallerWaits() throws Exception {
    try (var executor = Executors.newFixedThreadPool(2)) {
      CountDownLatch release = new CountDownLatch(1);
      CompletableFuture<String> holder = hold(DDL, release, executor);
      var waiting = executor.submit(() -> locks.withLock(Path.of(DDL.toString()), () -> "second"));

      assertThrows(TimeoutException.class, () -> waiting.get(200, TimeUnit.MILLISECONDS));
      release.countDown();

      assertEquals("second", waiting.get(5, TimeUnit.SECONDS));
      assertEquals("first", holder.get(5, TimeUnit.SECONDS));
    }
  }

  @Test
  void withLock_whenOtherMasterIsHeld_doesNotWait() throws Exception {
    try (var executor = Executors.newFixedThreadPool(2)) {
      CountDownLatch release = new CountDownLatch(1);
      CompletableFuture<String> holder = hold(DDL, release, executor);

      var other = executor.submit(() -> locks.withLock(DML, () -> "other"));

      assertEquals("other", other.get(5, TimeUnit.SECONDS));
      release.countDown();
      holder.get(5, TimeUnit.SECONDS);
    }
  }

  @Test
  void withLock_whenActionThrows_releasesTheLock() throws Exception {
    assertThrows(IllegalStateException.class, () -> locks.withLock(DDL, () -> {
      throw new IllegalStateException("boom");
    }));

    try (var executor = Executors.newSingleThreadExecutor()) {
      assertEquals("after", executor.submit(() -> locks.withLock(DDL, () -> "after")).get(5, TimeUnit.SECONDS));
    }
  }

  /** Takes the lock of {@code master} on another thread and keeps it until {@code release}. */
  private CompletableFuture<String> hold(Path master, CountDownLatch release, java.util.concurrent.Executor executor)
      throws InterruptedException {
    CountDownLatch held = new CountDownLatch(1);
    CompletableFuture<String> holder = CompletableFuture.supplyAsync(() -> locks.withLock(master, () -> {
      held.countDown();
      try {
        release.await(5, TimeUnit.SECONDS);
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
      }
      return "first";
    }), executor);
    assertTrue(held.await(5, TimeUnit.SECONDS));
    return holder;
  }
}
