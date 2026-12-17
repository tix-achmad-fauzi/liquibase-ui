package io.github.liquibaseui.app.config;

import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;

/**
 * Bounded worker pool for JDBC, Liquibase and Git work (docs/v7/TECH.md §8).
 *
 * <p>The pool has a fixed size and a bounded queue; when both are full, submissions are rejected
 * ({@code AbortPolicy}) rather than run on the caller's request thread. The submitting thread's
 * security context is propagated so audit entries record the logged-in user. On shutdown the pool
 * stops taking work and waits up to {@link #SHUTDOWN_GRACE} before interrupting running tasks.
 */
@Configuration(proxyBeanMethods = false)
public class ExecutionConfiguration {

  static final Duration SHUTDOWN_GRACE = Duration.ofSeconds(30);
  static final String THREAD_NAME_PREFIX = "lbui-worker-";

  @Bean(destroyMethod = "shutdownGracefully")
  public WorkerExecutorService appExecutorService(LiquibaseUiProperties properties) {
    LiquibaseUiProperties.Executor settings = properties.executor();
    ThreadPoolExecutor pool = new ThreadPoolExecutor(
        settings.threads(),
        settings.threads(),
        0L,
        TimeUnit.MILLISECONDS,
        queue(settings.queueCapacity()),
        namedThreads(),
        new ThreadPoolExecutor.AbortPolicy()
    );
    return new WorkerExecutorService(pool, SHUTDOWN_GRACE);
  }

  private static BlockingQueue<Runnable> queue(int capacity) {
    return capacity == 0 ? new SynchronousQueue<>() : new ArrayBlockingQueue<>(capacity);
  }

  private static ThreadFactory namedThreads() {
    AtomicInteger counter = new AtomicInteger();
    return runnable -> {
      Thread thread = new Thread(runnable, THREAD_NAME_PREFIX + counter.incrementAndGet());
      thread.setDaemon(false);
      return thread;
    };
  }

  /** Forwards to whatever strategy {@link SecurityContextHolder} holds at the time of the call. */
  enum CurrentSecurityContextStrategy implements SecurityContextHolderStrategy {
    INSTANCE;

    @Override
    public void clearContext() {
      SecurityContextHolder.clearContext();
    }

    @Override
    public SecurityContext getContext() {
      return SecurityContextHolder.getContext();
    }

    @Override
    public Supplier<SecurityContext> getDeferredContext() {
      return SecurityContextHolder.getDeferredContext();
    }

    @Override
    public void setContext(SecurityContext context) {
      SecurityContextHolder.setContext(context);
    }

    @Override
    public void setDeferredContext(Supplier<SecurityContext> deferredContext) {
      SecurityContextHolder.setDeferredContext(deferredContext);
    }

    @Override
    public SecurityContext createEmptyContext() {
      return SecurityContextHolder.createEmptyContext();
    }
  }

  /** Security-context-propagating executor that shuts its pool down gracefully. */
  public static final class WorkerExecutorService extends DelegatingSecurityContextExecutorService {

    private static final Logger LOG = LoggerFactory.getLogger(WorkerExecutorService.class);

    private final ExecutorService pool;
    private final Duration grace;

    WorkerExecutorService(ExecutorService pool, Duration grace) {
      super(pool);
      this.pool = pool;
      this.grace = grace;
      // The parent captures SecurityContextHolder's strategy at construction. Vaadin installs its
      // own strategy during startup, possibly after this bean exists; always use the current one.
      setSecurityContextHolderStrategy(CurrentSecurityContextStrategy.INSTANCE);
    }

    public void shutdownGracefully() {
      pool.shutdown();
      try {
        if (!pool.awaitTermination(grace.toMillis(), TimeUnit.MILLISECONDS)) {
          LOG.warn("Worker pool did not finish within {}; interrupting running tasks", grace);
          pool.shutdownNow();
        }
      } catch (InterruptedException exception) {
        pool.shutdownNow();
        Thread.currentThread().interrupt();
      }
    }
  }
}
