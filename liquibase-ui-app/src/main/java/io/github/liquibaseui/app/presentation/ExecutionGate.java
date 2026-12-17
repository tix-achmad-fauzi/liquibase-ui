package io.github.liquibaseui.app.presentation;

import java.util.List;
import java.util.Objects;

/**
 * Client-side enablement of Execute-style actions. It mirrors, but never replaces, the server-side
 * checks in {@code ExecutionService} (fingerprint, expiry, override reason, approval, lock): it only
 * decides whether a button may be enabled.
 *
 * <p>Execute is enabled only after a preview, when approval is granted, when a required override
 * reason has {@value #MIN_OVERRIDE_REASON_LENGTH}–{@value #MAX_OVERRIDE_REASON_LENGTH} characters
 * (the same bounds {@code ExecutionService} enforces), and — for protected environments — when the
 * typed connection name matches exactly.
 */
public record ExecutionGate(
    boolean previewOpened,
    boolean protectedEnvironment,
    String expectedConnectionName,
    String typedConnectionName,
    boolean approvalGranted,
    boolean overrideReasonRequired,
    String overrideReason
) {

  public static final int MIN_OVERRIDE_REASON_LENGTH = 20;
  public static final int MAX_OVERRIDE_REASON_LENGTH = 1000;

  public ExecutionGate {
    expectedConnectionName = Texts.nullToEmpty(expectedConnectionName);
    typedConnectionName = Texts.nullToEmpty(typedConnectionName);
    overrideReason = Texts.nullToEmpty(overrideReason);
  }

  /**
   * No preview yet, unprotected, approval granted (the default approval policy allows all), no
   * override needed.
   */
  public static ExecutionGate initial() {
    return new ExecutionGate(false, false, "", "", true, false, "");
  }

  public ExecutionGate withPreviewOpened(boolean value) {
    return new ExecutionGate(value, protectedEnvironment, expectedConnectionName, typedConnectionName,
        approvalGranted, overrideReasonRequired, overrideReason);
  }

  public ExecutionGate withProtectedEnvironment(boolean value, String connectionName) {
    return new ExecutionGate(previewOpened, value, connectionName, typedConnectionName,
        approvalGranted, overrideReasonRequired, overrideReason);
  }

  public ExecutionGate withTypedConnectionName(String value) {
    return new ExecutionGate(previewOpened, protectedEnvironment, expectedConnectionName, value,
        approvalGranted, overrideReasonRequired, overrideReason);
  }

  public ExecutionGate withApprovalGranted(boolean value) {
    return new ExecutionGate(previewOpened, protectedEnvironment, expectedConnectionName, typedConnectionName,
        value, overrideReasonRequired, overrideReason);
  }

  public ExecutionGate withOverrideReasonRequired(boolean value) {
    return new ExecutionGate(previewOpened, protectedEnvironment, expectedConnectionName, typedConnectionName,
        approvalGranted, value, overrideReason);
  }

  public ExecutionGate withOverrideReason(String value) {
    return new ExecutionGate(previewOpened, protectedEnvironment, expectedConnectionName, typedConnectionName,
        approvalGranted, overrideReasonRequired, value);
  }

  /** True when the trimmed override reason is within the bounds {@code ExecutionService} accepts. */
  public boolean overrideReasonValid() {
    int length = overrideReason.trim().length();
    return length >= MIN_OVERRIDE_REASON_LENGTH && length <= MAX_OVERRIDE_REASON_LENGTH;
  }

  /** True when the typed name satisfies a protected environment (always true when unprotected). */
  public boolean typedConfirmationSatisfied() {
    return !protectedEnvironment || expectedConnectionName.equals(typedConnectionName);
  }

  public boolean executionEnabled() {
    if (!previewOpened || !approvalGranted) {
      return false;
    }
    if (overrideReasonRequired && !overrideReasonValid()) {
      return false;
    }
    return typedConfirmationSatisfied();
  }

  /** Data fixes: at least one DML changeset selected and execution enabled. */
  public boolean dataFixRunEnabled(int selectedCount) {
    if (selectedCount < 0) {
      throw new IllegalArgumentException("selectedCount must be >= 0");
    }
    return selectedCount > 0 && executionEnabled();
  }

  /**
   * Rollback: execution enabled and a non-empty scope in which every row has a defined, supported
   * rollback.
   */
  public boolean rollbackExecuteEnabled(List<RollbackRowView> rows) {
    Objects.requireNonNull(rows, "rows are required");
    return executionEnabled() && !rows.isEmpty() && !rollbackBlocked(rows);
  }

  /** True when any scoped row cannot be rolled back (drives the honesty footer). */
  public static boolean rollbackBlocked(List<RollbackRowView> rows) {
    Objects.requireNonNull(rows, "rows are required");
    return rows.stream().anyMatch(row -> !row.executable());
  }
}
