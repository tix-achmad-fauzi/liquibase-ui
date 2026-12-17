package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.browserless.internal.MockVaadin;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * AC18: work runs off the UI thread, results return through {@link UI#access}, progress is visible
 * on the owner, detaching cancels, and failures become localized notifications.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class BackgroundTasksTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-background");

  private final ManualExecutor manual = new ManualExecutor();
  private Div owner;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @BeforeEach
  void attachOwner() {
    owner = new Div();
    UI.getCurrent().add(owner);
  }

  @Test
  void result_isAppliedOnlyThroughUiAccess_andOwnerIsBusyMeanwhile() throws Exception {
    AtomicReference<String> delivered = new AtomicReference<>();
    AtomicReference<String> workerThread = new AtomicReference<>();
    BackgroundTasks tasks = new BackgroundTasks(manual);

    tasks.run(owner, () -> {
      workerThread.set(Thread.currentThread().getName());
      return "done";
    }, delivered::set);

    assertBusy(true);
    manual.runNextOnWorkerThread();
    assertThat(workerThread.get()).isNotEqualTo(Thread.currentThread().getName());
    assertThat(delivered.get()).as("waits for UI access").isNull();
    assertBusy(true);

    MockVaadin.runUIQueue();

    assertThat(delivered.get()).isEqualTo("done");
    assertBusy(false);
  }

  @Test
  void coreException_showsLocalizedErrorAndRunsOnFailure() {
    AtomicBoolean succeeded = new AtomicBoolean();
    AtomicBoolean failed = new AtomicBoolean();

    inline().run(owner, () -> {
      throw new CoreException(ErrorCode.VAULT_LOCKED, "raw detail /srv/secret");
    }, ignored -> succeeded.set(true), () -> failed.set(true));

    assertThat(notificationTexts()).containsExactly("The vault is locked. An ADMIN must unlock it first.");
    assertThat(succeeded).isFalse();
    assertThat(failed).isTrue();
    assertBusy(false);
  }

  @Test
  void unexpectedException_showsGenericErrorWithoutRawText() {
    inline().run(owner, () -> {
      throw new IllegalStateException("jdbc:postgresql://admin:hunter2@db/orders");
    }, ignored -> { });

    assertThat(notificationTexts()).containsExactly("Something went wrong. See the server log for details.");
  }

  @Test
  void fullWorkerPool_showsServerBusy() {
    AtomicBoolean failed = new AtomicBoolean();
    BackgroundTasks tasks = new BackgroundTasks(runnable -> {
      throw new RejectedExecutionException("queue full");
    });

    tasks.run(owner, () -> "never", ignored -> { }, () -> failed.set(true));

    assertThat(notificationTexts()).containsExactly("The server is busy. Try again in a moment.");
    assertThat(failed).isTrue();
    assertBusy(false);
  }

  @Test
  void ownerDetachedBeforeStart_cancelsWorkAndCallbacks() throws Exception {
    AtomicBoolean worked = new AtomicBoolean();
    AtomicBoolean called = new AtomicBoolean();
    new BackgroundTasks(manual).run(owner, () -> {
      worked.set(true);
      return "late";
    }, ignored -> called.set(true), () -> called.set(true));

    UI.getCurrent().remove(owner);
    assertBusy(false);
    manual.runNextOnWorkerThread();
    MockVaadin.runUIQueue();

    assertThat(worked).as("cancelled before it started").isFalse();
    assertThat(called).isFalse();
    assertThat(notificationTexts()).isEmpty();
  }

  @Test
  void ownerDetachedWhileRunning_interruptsWorkAndDropsResult() throws Exception {
    CountDownLatch started = new CountDownLatch(1);
    AtomicBoolean interrupted = new AtomicBoolean();
    AtomicBoolean called = new AtomicBoolean();
    new BackgroundTasks(manual).run(owner, () -> {
      started.countDown();
      try {
        new CountDownLatch(1).await(10, TimeUnit.SECONDS);
      } catch (InterruptedException exception) {
        interrupted.set(true);
        throw exception;
      }
      return "late";
    }, ignored -> called.set(true), () -> called.set(true));

    Thread worker = manual.startNextOnWorkerThread();
    assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
    UI.getCurrent().remove(owner);
    worker.join(5000);
    MockVaadin.runUIQueue();

    assertThat(interrupted).isTrue();
    assertThat(called).isFalse();
    assertThat(notificationTexts()).as("cancellation is not an error").isEmpty();
  }

  @Test
  void handleCancel_dropsResult() throws Exception {
    AtomicBoolean called = new AtomicBoolean();
    BackgroundTasks.Handle handle = new BackgroundTasks(manual).run(owner, () -> "x", ignored -> called.set(true));

    handle.cancel();
    manual.runNextOnWorkerThread();
    MockVaadin.runUIQueue();

    assertThat(called).isFalse();
    assertBusy(false);
  }

  @Test
  void ownerStaysBusyUntilItsLastTaskFinishes() throws Exception {
    AtomicInteger delivered = new AtomicInteger();
    BackgroundTasks tasks = new BackgroundTasks(manual);
    tasks.run(owner, () -> 1, ignored -> delivered.incrementAndGet());
    tasks.run(owner, () -> 2, ignored -> delivered.incrementAndGet());

    manual.runNextOnWorkerThread();
    MockVaadin.runUIQueue();
    assertBusy(true);
    manual.runNextOnWorkerThread();
    MockVaadin.runUIQueue();

    assertThat(delivered).hasValue(2);
    assertBusy(false);
  }

  @Test
  void detachedOwner_runsNothing() {
    Div detached = new Div();

    BackgroundTasks.Handle handle = new BackgroundTasks(manual).run(detached, () -> "x", ignored -> { });

    assertThat(handle).isSameAs(BackgroundTasks.Handle.NONE);
    assertThat(manual.queued()).isZero();
  }

  @Test
  void callbackFailureOnInlineExecutor_reachesTheCaller() {
    BackgroundTasks tasks = inline();

    assertThatThrownBy(() -> tasks.run(owner, () -> "x", ignored -> {
      throw new IllegalArgumentException("bug in view code");
    })).isInstanceOf(IllegalArgumentException.class);
  }

  private void assertBusy(boolean busy) {
    assertThat(owner.getElement().getAttribute("aria-busy")).isEqualTo(busy ? "true" : null);
    assertThat(owner.getClassNames().contains(BackgroundTasks.BUSY_CLASS_NAME)).isEqualTo(busy);
  }

  private List<String> notificationTexts() {
    roundTrip();
    return $(Notification.class).all().stream().map(notification -> test(notification).getText()).toList();
  }

  private static BackgroundTasks inline() {
    Executor inline = Runnable::run;
    return new BackgroundTasks(inline);
  }

  /** Queues submitted work; the test runs it on a separate worker thread when it chooses. */
  private static final class ManualExecutor implements Executor {

    private final Deque<Runnable> queue = new ArrayDeque<>();
    private final List<Thread> threads = new ArrayList<>();

    @Override
    public synchronized void execute(Runnable command) {
      queue.add(command);
    }

    synchronized int queued() {
      return queue.size();
    }

    void runNextOnWorkerThread() throws InterruptedException {
      startNextOnWorkerThread().join(5000);
    }

    Thread startNextOnWorkerThread() {
      Runnable next;
      synchronized (this) {
        next = queue.removeFirst();
      }
      Thread thread = new Thread(next, "test-worker-" + threads.size());
      threads.add(thread);
      thread.start();
      return thread;
    }
  }
}
