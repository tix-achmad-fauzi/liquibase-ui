package io.github.liquibaseui.core.domain.operation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class OperationFingerprintTest {

  @Test
  void fromCore_whenCalledWithSameInput_returnsDeterministicFingerprint() {
    OperationId operationId = OperationId.random();
    ConnectionId connectionId = ConnectionId.random();
    Instant createdAt = Instant.parse("2026-08-30T12:00:00Z");

    OperationFingerprint first = OperationFingerprint.fromCore(
        operationId,
        connectionId,
        OperationType.DDL_UPDATE,
        "SELECT 1;",
        createdAt
    );
    OperationFingerprint second = OperationFingerprint.fromCore(
        operationId,
        connectionId,
        OperationType.DDL_UPDATE,
        "SELECT 1;",
        createdAt
    );

    assertThat(first.value()).isEqualTo(second.value());
  }
}
