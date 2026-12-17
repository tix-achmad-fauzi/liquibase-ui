package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

/** Guard clauses that must fail before any connection is opened. */
class LiquibaseUpdateExecutorTest {

  private final LiquibaseUpdateExecutor executor = new LiquibaseUpdateExecutor(new LiquibaseCommandRunner(
      new LiquibaseConnectionRuntime(
          connectionId -> Optional.empty(),
          unused(SecretStore.class),
          unused(ArtifactRegistry.class),
          List.of(),
          request -> {
            throw new AssertionError("no tunnel expected");
          },
          new ConnectionFailureClassifier()
      )));

  @Test
  void execute_rollbackWithoutMatchingTarget_failsBeforeConnecting() {
    ConnectionId id = ConnectionId.random();
    OperationType type = OperationType.ROLLBACK_TAG;

    assertCode(() -> executor.execute(id, type, 1, type.trackingTable(), type.lockTable()), ErrorCode.VALIDATION_FAILED,
        "rollback target");
    assertCode(() -> executor.execute(id, type, 1, type.trackingTable(), type.lockTable(), RollbackTarget.byCount(1)),
        ErrorCode.VALIDATION_FAILED, "rollback target");
  }

  @Test
  void execute_releaseLockAndEmptyPromotion_areRefused() {
    ConnectionId id = ConnectionId.random();
    OperationType release = OperationType.RELEASE_LOCK;
    OperationType promotion = OperationType.DDL_PROMOTION;

    assertCode(() -> executor.execute(id, release, 0, release.trackingTable(), release.lockTable()),
        ErrorCode.VALIDATION_FAILED, "lock service");
    assertCode(() -> executor.execute(id, promotion, 0, promotion.trackingTable(), promotion.lockTable()),
        ErrorCode.VALIDATION_FAILED, "at least one");
  }

  @Test
  void execute_whenTrackingTablesDoNotMatchType_failsBeforeConnecting() {
    ConnectionId id = ConnectionId.random();

    assertCode(() -> executor.execute(id, OperationType.DML_UPDATE, 0, "DATABASECHANGELOG", "DATABASECHANGELOGLOCK"),
        ErrorCode.VALIDATION_FAILED, "DATABASECHANGELOG_DML");
    assertCode(() -> executor.execute(id, OperationType.DDL_UPDATE, 0, "DATABASECHANGELOG_DML", "DATABASECHANGELOGLOCK_DML"),
        ErrorCode.VALIDATION_FAILED, "DATABASECHANGELOG and");
  }

  @Test
  void execute_whenConnectionNotOpen_failsWithRuntimeError() {
    OperationType type = OperationType.DDL_UPDATE;

    assertCode(() -> executor.execute(ConnectionId.random(), type, 0, type.trackingTable(), type.lockTable()),
        ErrorCode.VALIDATION_FAILED, LiquibaseConnectionRuntime.NOT_OPEN_MESSAGE);
  }

  private static void assertCode(ThrowingCallable call, ErrorCode code, String messagePart) {
    assertThatThrownBy(call)
        .isInstanceOf(CoreException.class)
        .hasMessageContaining(messagePart)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(code));
  }

  private static <T> T unused(Class<T> type) {
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
      throw new AssertionError("unexpected call to " + method.getName());
    }));
  }
}
