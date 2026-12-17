package io.github.liquibaseui.app.presentation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ExecutionGateTest {

  @Test
  void executionEnabled_whenPreviewNotOpened_isDisabled() {
    ExecutionGate gate = ExecutionGate.initial();

    assertFalse(gate.executionEnabled());
    assertTrue(gate.withPreviewOpened(true).executionEnabled());
  }

  @Test
  void executionEnabled_whenProtected_requiresTypedConnectionMatch() {
    ExecutionGate gate = ExecutionGate.initial()
        .withProtectedEnvironment(true, "orders-prod")
        .withTypedConnectionName("orders-stage")
        .withPreviewOpened(true);

    assertFalse(gate.executionEnabled());
    assertTrue(gate.withTypedConnectionName("orders-prod").executionEnabled());
  }

  @Test
  void executionEnabled_whenTypedNameDiffersOnlyByCase_isDisabled() {
    ExecutionGate gate = ExecutionGate.initial()
        .withProtectedEnvironment(true, "orders-prod")
        .withTypedConnectionName("ORDERS-PROD")
        .withPreviewOpened(true);

    assertFalse(gate.executionEnabled());
  }

  @Test
  void executionEnabled_whenApprovalNotGranted_isDisabled() {
    ExecutionGate gate = ExecutionGate.initial().withPreviewOpened(true).withApprovalGranted(false);

    assertFalse(gate.executionEnabled());
    assertTrue(gate.withApprovalGranted(true).executionEnabled());
  }

  @Test
  void executionEnabled_whenOverrideRequired_needsReasonOfTwentyToThousandCharacters() {
    ExecutionGate gate = ExecutionGate.initial().withPreviewOpened(true).withOverrideReasonRequired(true);

    assertFalse(gate.executionEnabled());
    assertFalse(gate.withOverrideReason("   too short reason  ").executionEnabled());
    assertTrue(gate.withOverrideReason("Hotfix approved in CAB-1234").executionEnabled());
    assertTrue(gate.withOverrideReason("x".repeat(ExecutionGate.MAX_OVERRIDE_REASON_LENGTH)).executionEnabled());
    assertFalse(gate.withOverrideReason("x".repeat(ExecutionGate.MAX_OVERRIDE_REASON_LENGTH + 1)).executionEnabled());
    assertTrue(gate.withOverrideReasonRequired(false).executionEnabled());
  }

  @Test
  void overrideReason_whenNull_isEmptyAndInvalid() {
    ExecutionGate gate = ExecutionGate.initial().withOverrideReason(null);

    assertTrue(gate.overrideReason().isEmpty());
    assertFalse(gate.overrideReasonValid());
  }

  @Test
  void typedConfirmationSatisfied_whenUnprotected_isTrueRegardlessOfText() {
    assertTrue(ExecutionGate.initial().withTypedConnectionName("anything").typedConfirmationSatisfied());
    assertFalse(ExecutionGate.initial().withProtectedEnvironment(true, "prod").typedConfirmationSatisfied());
  }

  @Test
  void dataFixRunEnabled_whenRowsSelected_requiresPreviewBeforeRunIsEnabled() {
    ExecutionGate gate = ExecutionGate.initial();

    assertFalse(gate.dataFixRunEnabled(2));
    assertTrue(gate.withPreviewOpened(true).dataFixRunEnabled(2));
    assertFalse(gate.withPreviewOpened(true).dataFixRunEnabled(0));
    assertThrows(IllegalArgumentException.class, () -> gate.dataFixRunEnabled(-1));
  }

  @Test
  void rollbackExecuteEnabled_whenUnsupportedRowsPresent_blocksExecution() {
    ExecutionGate gate = ExecutionGate.initial().withPreviewOpened(true);
    List<RollbackRowView> mixed = List.of(
        new RollbackRowView(1, "c1", "rollback-1", true, true, ""),
        new RollbackRowView(2, "c2", "", false, false, "rollback undefined")
    );
    List<RollbackRowView> supported = List.of(new RollbackRowView(1, "c1", "rollback-1", true, true, ""));

    assertFalse(gate.rollbackExecuteEnabled(mixed));
    assertTrue(ExecutionGate.rollbackBlocked(mixed));
    assertTrue(gate.rollbackExecuteEnabled(supported));
    assertFalse(ExecutionGate.rollbackBlocked(supported));
  }

  @Test
  void rollbackExecuteEnabled_whenScopeEmptyOrNoPreview_isDisabled() {
    List<RollbackRowView> supported = List.of(new RollbackRowView(1, "c1", "rollback-1", true, true, ""));

    assertFalse(ExecutionGate.initial().withPreviewOpened(true).rollbackExecuteEnabled(List.of()));
    assertFalse(ExecutionGate.initial().rollbackExecuteEnabled(supported));
  }

  @Test
  void rollbackExecuteEnabled_whenProtectedAndNameNotTyped_isDisabled() {
    ExecutionGate gate = ExecutionGate.initial().withPreviewOpened(true).withProtectedEnvironment(true, "prod");
    List<RollbackRowView> supported = List.of(new RollbackRowView(1, "c1", "rollback-1", true, true, ""));

    assertFalse(gate.rollbackExecuteEnabled(supported));
    assertTrue(gate.withTypedConnectionName("prod").rollbackExecuteEnabled(supported));
  }
}
