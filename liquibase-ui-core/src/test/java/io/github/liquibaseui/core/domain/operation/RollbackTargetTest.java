package io.github.liquibaseui.core.domain.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RollbackTargetTest {

  private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

  @Test
  void factories_validateAndMapToOperationTypes() {
    assertThat(RollbackTarget.byTag(" v1 ").tag()).isEqualTo("v1");
    assertThat(RollbackTarget.byTag("v1").selector().operationType()).isEqualTo(OperationType.ROLLBACK_TAG);
    assertThat(RollbackTarget.byCount(3).selector().operationType()).isEqualTo(OperationType.ROLLBACK_COUNT);
    assertThat(RollbackTarget.byDate(NOW).selector().operationType()).isEqualTo(OperationType.ROLLBACK_DATE);
    assertThatThrownBy(() -> RollbackTarget.byTag(" ")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> RollbackTarget.byCount(0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void canonical_isStablePerTarget() {
    assertThat(RollbackTarget.byTag("v1").canonical()).isEqualTo("TAG:v1");
    assertThat(RollbackTarget.byCount(2).canonical()).isEqualTo("COUNT:2");
    assertThat(RollbackTarget.byDate(NOW).canonical()).isEqualTo("DATE:2026-12-09T10:00:00Z");
  }

  @Test
  void operationPlan_rejectsTargetForAnotherType() {
    OperationPlan plan = new OperationPlan(OperationId.random(), ConnectionId.random(), OperationType.ROLLBACK_TAG, "SQL", NOW);

    assertThatThrownBy(() -> new OperationPlan(
        plan.id(), plan.connectionId(), OperationType.DDL_UPDATE, plan.previewSql(), plan.createdAt(), plan.expiresAt(),
        plan.fingerprint(), false, false, plan.trackingTableName(), plan.lockTableName(), null, 0,
        RollbackTarget.byCount(1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(plan.rollbackTargetOptional()).isEmpty();
  }
}
