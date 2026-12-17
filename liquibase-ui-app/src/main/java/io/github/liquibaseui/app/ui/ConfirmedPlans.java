package io.github.liquibaseui.app.ui;

import io.github.liquibaseui.app.presentation.ExecutionGate;
import io.github.liquibaseui.core.domain.operation.OperationPlan;

/** Builds the plan handed to {@code ExecutionService} from a previewed plan and the gate's state. */
final class ConfirmedPlans {

  private ConfirmedPlans() {
  }

  /**
   * The previewed plan as confirmed by the user: preview opened, the environment's protection and
   * the override reason. None of these are covered by the fingerprint, which stays the previewed one.
   */
  static OperationPlan of(OperationPlan previewed, ExecutionGate gate) {
    String reason = gate.overrideReasonRequired() ? gate.overrideReason().trim() : previewed.overrideReason();
    return new OperationPlan(
        previewed.id(),
        previewed.connectionId(),
        previewed.type(),
        previewed.previewSql(),
        previewed.createdAt(),
        previewed.expiresAt(),
        previewed.fingerprint(),
        true,
        gate.protectedEnvironment(),
        previewed.trackingTableName(),
        previewed.lockTableName(),
        reason,
        previewed.eligibleChangesetCount(),
        previewed.rollbackTarget(),
        previewed.promotionTag()
    );
  }
}
