package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.app.presentation.ExecutionGate;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ConfirmedPlansTest {

  @Test
  void of_whenPlanHasAPromotionTag_keepsItWithTheFingerprint() {
    OperationPlan previewed = new OperationPlan(OperationId.random(), ConnectionId.random(),
        OperationType.DDL_PROMOTION, "SELECT 1;", Instant.parse("2026-12-17T09:00:00Z"))
        .withPromotionTag("release-1");

    OperationPlan confirmed = ConfirmedPlans.of(previewed, ExecutionGate.initial());

    assertThat(confirmed.promotionTag()).isEqualTo("release-1");
    assertThat(confirmed.fingerprint()).isEqualTo(previewed.fingerprint());
    assertThat(confirmed.previewOpened()).isTrue();
  }
}
