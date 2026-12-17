package io.github.liquibaseui.engine.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import liquibase.lockservice.LockServiceFactory;
import org.junit.jupiter.api.Test;

/** {@code LockServiceFactory.resetAll()} replaces the singleton, which makes resets observable. */
class LiquibaseServiceCachesTest {

  @Test
  void exit_whenNoOtherOperationInFlight_resetsFactories() {
    LiquibaseServiceCaches.enter();
    LockServiceFactory before = LockServiceFactory.getInstance();

    LiquibaseServiceCaches.exit();

    assertThat(LockServiceFactory.getInstance()).isNotSameAs(before);
  }

  @Test
  void exit_whileAnotherOperationInFlight_doesNotReset() throws Exception {
    ExecutorService other = Executors.newSingleThreadExecutor();
    CountDownLatch otherEntered = new CountDownLatch(1);
    CountDownLatch releaseOther = new CountDownLatch(1);
    try {
      Future<?> inFlight = other.submit(() -> {
        LiquibaseServiceCaches.enter();
        otherEntered.countDown();
        try {
          releaseOther.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
        } finally {
          LiquibaseServiceCaches.exit();
        }
        return null;
      });
      assertThat(otherEntered.await(10, TimeUnit.SECONDS)).isTrue();
      LiquibaseServiceCaches.enter();
      LockServiceFactory during = LockServiceFactory.getInstance();

      LiquibaseServiceCaches.exit();

      assertThat(LockServiceFactory.getInstance()).as("no reset while another operation runs").isSameAs(during);
      releaseOther.countDown();
      inFlight.get(10, TimeUnit.SECONDS);
      assertThat(LockServiceFactory.getInstance()).as("the last operation out resets").isNotSameAs(during);
    } finally {
      other.shutdownNow();
    }
  }
}
