package io.github.liquibaseui.core.domain.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class OperationPlanTest {

  @Test
  void legacyConstructor_whenCalled_setsDefaultsFromOperationType() {
    Instant createdAt = Instant.parse("2026-08-30T12:00:00Z");
    OperationPlan plan = new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DML_UPDATE,
        "SELECT 1;",
        createdAt
    );

    assertThat(plan.trackingTableName()).isEqualTo("DATABASECHANGELOG_DML");
    assertThat(plan.lockTableName()).isEqualTo("DATABASECHANGELOGLOCK_DML");
    assertThat(plan.expiredAt(createdAt)).isFalse();
  }

  @Test
  void withPromotionTag_whenPlanIsNotAPromotion_throwsError() {
    OperationPlan plan = new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DDL_UPDATE,
        "SELECT 1;",
        Instant.parse("2026-08-30T12:00:00Z")
    );

    assertThatThrownBy(() -> plan.withPromotionTag("release-1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("only allowed for DDL_PROMOTION");
    assertThat(plan.withPromotionTag("  ").promotionTag()).isNull();
  }

  @Test
  void canonicalConstructor_whenExpireAtIsNotAfterCreatedAt_throwsError() {
    Instant now = Instant.parse("2026-08-30T12:00:00Z");

    assertThatThrownBy(() -> new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DDL_UPDATE,
        "SELECT 1;",
        now,
        now,
        "fingerprint",
        false,
        false,
        "DATABASECHANGELOG",
        "DATABASECHANGELOGLOCK",
        null,
        0
    )).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("expiresAt must be after createdAt");
  }
}
