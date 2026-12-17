package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.shared.Registration;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

/**
 * Runs JDBC, Liquibase and Git work off the UI thread and returns to the UI (docs/v7/TECH.md §8,
 * AC18).
 *
 * <ul>
 *   <li>The work runs on the bounded worker executor (security context propagated). The UI thread
 *       never blocks on it.</li>
 *   <li>The result is applied in {@link UI#access} and reaches the browser by server push. If the
 *       calling thread already holds the session lock (an inline executor in tests), it is applied
 *       directly.</li>
 *   <li>Progress: while work runs, the owner carries {@code aria-busy="true"} and the
 *       {@value #BUSY_CLASS_NAME} class, which the theme stylesheet renders as busy.</li>
 *   <li>When the owner detaches, the work is cancelled (interrupted) and no callback runs.</li>
 *   <li>A {@link CoreException} becomes a localized {@code error.<CODE>} notification; any other
 *       failure becomes {@code error.UNEXPECTED_ENGINE_ERROR}; a full worker pool becomes
 *       {@code error.server-busy}. Raw exception text never reaches the browser.</li>
 * </ul>
 */
@org.springframework.stereotype.Component
public class BackgroundTasks {

  /** CSS class set on an owner while at least one of its tasks runs. */
  public static final String BUSY_CLASS_NAME = "lbui-busy";
  static final String SERVER_BUSY_KEY = "error.server-busy";
  static final int NOTIFICATION_DURATION_MS = 5000;

  private static final Logger LOG = LoggerFactory.getLogger(BackgroundTasks.class);
  private static final String BUSY_COUNT = BackgroundTasks.class.getName() + ".busyCount";
  private static final Runnable NOTHING = () -> {
  };

  private final Executor executor;

  @Autowired
  public BackgroundTasks(@Qualifier("appExecutorService") ExecutorService executor) {
    this((Executor) executor);
  }

  /** For tests: an inline executor runs the work on the calling (UI) thread. */
  public BackgroundTasks(Executor executor) {
    this.executor = Objects.requireNonNull(executor, "executor is required");
  }

  /** A submitted task. Cancelling it interrupts the work and suppresses every callback. */
  public interface Handle {

    /** A handle for work that was never started (owner not attached). */
    Handle NONE = () -> {
    };

    void cancel();
  }

  /**
   * Runs {@code work} off-thread and hands its result to {@code onSuccess} on {@code owner}'s UI.
   * Does nothing when {@code owner} is not attached. Call it from the UI thread.
   */
  public <T> Handle run(Component owner, Callable<T> work, Consumer<T> onSuccess) {
    return run(owner, work, onSuccess, NOTHING);
  }

  /**
   * As {@link #run(Component, Callable, Consumer)}; {@code onFailure} runs on the UI after the
   * error notification, for example to re-enable a button. It does not run after cancellation.
   */
  public <T> Handle run(Component owner, Callable<T> work, Consumer<T> onSuccess, Runnable onFailure) {
    Objects.requireNonNull(owner, "owner is required");
    Objects.requireNonNull(work, "work is required");
    Objects.requireNonNull(onSuccess, "onSuccess is required");
    Objects.requireNonNull(onFailure, "onFailure is required");
    UI ui = owner.getUI().orElse(null);
    if (ui == null) {
      return Handle.NONE;
    }
    RunningTask<T> task = new RunningTask<>(ui, owner, work, onSuccess, onFailure);
    task.start();
    return task;
  }

  private final class RunningTask<T> implements Handle {

    private final UI ui;
    private final Component owner;
    private final Callable<T> work;
    private final Consumer<T> onSuccess;
    private final Runnable onFailure;
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicBoolean finished = new AtomicBoolean();
    private final FutureTask<Void> future;
    private Registration detachRegistration;

    private RunningTask(UI ui, Component owner, Callable<T> work, Consumer<T> onSuccess, Runnable onFailure) {
      this.ui = ui;
      this.owner = owner;
      this.work = work;
      this.onSuccess = onSuccess;
      this.onFailure = onFailure;
      this.future = new FutureTask<>(this::execute, null) {
        @Override
        protected void setException(Throwable failure) {
          super.setException(failure);
          // execute() handles every failure of the work itself. What reaches here comes from a
          // callback applied directly on a thread holding the session lock (inline executor):
          // surface it to that caller instead of hiding it in the future.
          if (failure instanceof RuntimeException runtimeException) {
            throw runtimeException;
          }
          if (failure instanceof Error error) {
            throw error;
          }
          throw new IllegalStateException(failure);
        }
      };
    }

    private void start() {
      markBusy(owner, 1);
      detachRegistration = owner.addDetachListener(event -> cancel());
      try {
        executor.execute(future);
      } catch (RejectedExecutionException exception) {
        LOG.warn("Background task rejected: worker pool is full or shutting down");
        finish();
        showError(ui, SERVER_BUSY_KEY);
        onFailure.run();
      }
    }

    @Override
    public void cancel() {
      if (cancelled.compareAndSet(false, true)) {
        future.cancel(true);
        finishOnUi();
      }
    }

    private void execute() {
      T result;
      try {
        result = work.call();
      } catch (CoreException exception) {
        fail("error." + exception.getCode().name());
        return;
      } catch (Exception exception) {
        if (!cancelled.get()) {
          LOG.warn("Background task failed: {}", exception.getClass().getName());
        }
        fail("error." + ErrorCode.UNEXPECTED_ENGINE_ERROR.name());
        return;
      }
      deliver(() -> onSuccess.accept(result));
    }

    private void fail(String messageKey) {
      deliver(() -> {
        showError(ui, messageKey);
        onFailure.run();
      });
    }

    /** Applies {@code callback} on the UI unless the task was cancelled meanwhile. */
    private void deliver(Runnable callback) {
      if (cancelled.get()) {
        return;
      }
      onUi(() -> {
        if (cancelled.get()) {
          return;
        }
        finish();
        callback.run();
      });
    }

    private void finishOnUi() {
      onUi(this::finish);
    }

    /** Clears the busy marker and the detach listener once; runs with the session lock held. */
    private void finish() {
      if (finished.compareAndSet(false, true)) {
        if (detachRegistration != null) {
          detachRegistration.remove();
        }
        markBusy(owner, -1);
      }
    }

    private void onUi(Runnable command) {
      if (ui.getSession() != null && ui.getSession().hasLock()) {
        command.run();
        return;
      }
      try {
        ui.access(command::run);
      } catch (UIDetachedException exception) {
        LOG.debug("UI detached before a background task finished; result dropped");
      }
    }
  }

  /** Adds {@code delta} to the owner's running-task count and keeps its busy marker in sync. */
  private static void markBusy(Component owner, int delta) {
    Integer current = (Integer) ComponentUtil.getData(owner, BUSY_COUNT);
    int next = Math.max(0, (current == null ? 0 : current) + delta);
    ComponentUtil.setData(owner, BUSY_COUNT, next == 0 ? null : next);
    if (next > 0) {
      owner.getElement().setAttribute("aria-busy", "true");
      owner.getElement().getClassList().add(BUSY_CLASS_NAME);
    } else {
      owner.getElement().removeAttribute("aria-busy");
      owner.getElement().getClassList().remove(BUSY_CLASS_NAME);
    }
  }

  private static void showError(UI ui, String messageKey) {
    Notification notification = new Notification(ui.getTranslation(messageKey), NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(NotificationVariant.ERROR);
    notification.open();
  }
}
