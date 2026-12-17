package io.github.liquibaseui.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.security.AuthenticatedUserProvider;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionOperationLock;
import io.github.liquibaseui.core.port.OsUserProvider;
import io.github.liquibaseui.core.service.AuditService;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.ConnectionService;
import io.github.liquibaseui.core.service.DriftDetectionService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.LockService;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.OverviewService;
import io.github.liquibaseui.core.service.ProjectService;
import io.github.liquibaseui.core.service.PromotionGateService;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.SchemaToolsService;
import io.github.liquibaseui.core.service.StatusService;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import io.github.liquibaseui.store.vault.EncryptedSecretStore;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(classes = LiquibaseUiApplication.class)
class ApplicationContextWiringTest {

  private static final Path DATA_DIR = tempDirectory("lbui-wiring-data");
  private static final Path WORKSPACE_ROOT = tempDirectory("lbui-wiring-ws");

  private static final List<Class<?>> CORE_SERVICES = List.of(
      ProjectService.class,
      EnvironmentService.class,
      ConnectionService.class,
      ChangelogService.class,
      StatusService.class,
      OperationPlanner.class,
      ExecutionService.class,
      PromotionGateService.class,
      OverviewService.class,
      AuditService.class,
      RollbackService.class,
      LockService.class,
      SchemaToolsService.class,
      DriftDetectionService.class
  );

  @Autowired
  private ApplicationContext context;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    registry.add("liquibase-ui.data-dir", DATA_DIR::toString);
    registry.add("liquibase-ui.workspace-root", WORKSPACE_ROOT::toString);
    registry.add("liquibase-ui.executor.threads", () -> "2");
    registry.add("liquibase-ui.executor.queue-capacity", () -> "4");
  }

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void context_containsExactlyOneBeanForEveryCoreService() {
    for (Class<?> service : CORE_SERVICES) {
      assertEquals(1, context.getBeanNamesForType(service).length, service.getSimpleName());
      assertNotNull(context.getBean(service), service.getSimpleName());
    }
  }

  @Test
  void connectionOperationLock_isSingletonShared() {
    assertEquals(1, context.getBeanNamesForType(ConnectionOperationLock.class).length);
    assertSame(context.getBean(ConnectionOperationLock.class), context.getBean(ConnectionOperationLock.class));
    assertTrue(context.isSingleton(context.getBeanNamesForType(ConnectionOperationLock.class)[0]));
  }

  @Test
  void stores_useConfiguredDataDirectory() throws IOException {
    assertTrue(Files.exists(DATA_DIR.resolve("audit.mv.db")), "audit database created in data dir");
    assertInstanceOf(EncryptedSecretStore.class, context.getBean(io.github.liquibaseui.core.port.SecretStore.class));
    assertEquals(DATA_DIR.toRealPath(), context.getBean("dataDirectory", Path.class).toRealPath());
    LiquibaseUiProperties properties = context.getBean(LiquibaseUiProperties.class);
    assertEquals(DATA_DIR.toRealPath(), properties.dataDir().toRealPath());
    assertEquals(WORKSPACE_ROOT.toRealPath(), properties.workspaceRoot().toRealPath());
  }

  @Test
  void actingUser_isAuthenticatedUsernameOrSystem() {
    OsUserProvider userProvider = context.getBean(OsUserProvider.class);
    assertInstanceOf(AuthenticatedUserProvider.class, userProvider);

    assertEquals(AuthenticatedUserProvider.SYSTEM_USER, userProvider.currentUser());

    authenticate("alice");
    assertEquals("alice", userProvider.currentUser());
  }

  @Test
  void executor_propagatesSecurityContextToWorkerThreads() throws Exception {
    ExecutorService executor = context.getBean(ExecutorService.class);
    OsUserProvider userProvider = context.getBean(OsUserProvider.class);
    authenticate("bob");

    String actorOnWorker = executor.submit(userProvider::currentUser).get(5, TimeUnit.SECONDS);
    String threadName = executor.submit(() -> Thread.currentThread().getName()).get(5, TimeUnit.SECONDS);

    assertEquals("bob", actorOnWorker);
    assertTrue(threadName.startsWith(ExecutionConfiguration.THREAD_NAME_PREFIX), threadName);
  }

  @Test
  void statusAndLockSeams_runThroughConnectionRuntime() {
    ConnectionId connectionId = ConnectionId.random();

    CoreException status = assertThrows(
        CoreException.class,
        () -> context.getBean(StatusService.class).status(connectionId)
    );
    CoreException lock = assertThrows(
        CoreException.class,
        () -> context.getBean(LockService.class).inspect(connectionId)
    );

    assertEquals(ErrorCode.VALIDATION_FAILED, status.getCode());
    assertEquals(LiquibaseConnectionRuntime.NOT_OPEN_MESSAGE, status.getMessage());
    assertEquals(ErrorCode.VALIDATION_FAILED, lock.getCode());
    assertEquals(LiquibaseConnectionRuntime.NOT_OPEN_MESSAGE, lock.getMessage());
  }

  @Test
  void previewAndRollbackSeams_runThroughConnectionRuntime() {
    ConnectionId connectionId = ConnectionId.random();

    CoreException preview = assertThrows(
        CoreException.class,
        () -> context.getBean(OperationPlanner.class).planUpdate(connectionId)
    );
    CoreException rollback = assertThrows(
        CoreException.class,
        () -> context.getBean(RollbackService.class).planByCount(connectionId, 1)
    );

    assertEquals(ErrorCode.VALIDATION_FAILED, preview.getCode());
    assertEquals(LiquibaseConnectionRuntime.NOT_OPEN_MESSAGE, preview.getMessage());
    assertEquals(ErrorCode.VALIDATION_FAILED, rollback.getCode());
    assertEquals(LiquibaseConnectionRuntime.NOT_OPEN_MESSAGE, rollback.getMessage());
  }

  private static void authenticate(String username) {
    SecurityContextHolder.getContext().setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(username, null, List.of())
    );
  }

  private static Path tempDirectory(String prefix) {
    try {
      return Files.createTempDirectory(prefix);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
