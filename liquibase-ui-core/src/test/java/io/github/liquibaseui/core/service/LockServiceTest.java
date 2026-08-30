package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LockServiceTest {

  @Test
  void release_whenProtectedWithoutConfirmation_throwsGateOverrideRequired() {
    LockService service = new LockService(
        connectionId -> new LockService.LockInfo(true, "worker-1", Instant.parse("2026-08-30T11:00:00Z")),
        connectionId -> true
    );

    assertThatThrownBy(() -> service.release(ConnectionId.random(), true, false))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.GATE_OVERRIDE_REQUIRED);
  }

  @Test
  void release_whenNotLocked_throwsValidationError() {
    LockService service = new LockService(
        connectionId -> new LockService.LockInfo(false, null, null),
        connectionId -> true
    );

    assertThatThrownBy(() -> service.release(ConnectionId.random(), false, true))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }
}
