package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.operation.OperationPlan;
import java.util.Objects;

public interface ApprovalPolicy {

  ApprovalDecision evaluate(OperationPlan plan);

  static ApprovalPolicy allowAll() {
    return plan -> ApprovalDecision.approved("No approval required");
  }

  record ApprovalDecision(boolean approved, String reason) {
    public ApprovalDecision {
      Objects.requireNonNull(reason, "reason is required");
    }

    public static ApprovalDecision approved(String reason) {
      return new ApprovalDecision(true, reason);
    }

    public static ApprovalDecision denied(String reason) {
      return new ApprovalDecision(false, reason);
    }
  }
}
