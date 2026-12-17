package io.github.liquibaseui.app.view.preview;

import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.service.OperationPlanner;
import java.util.List;
import java.util.Objects;

/**
 * Builds the fingerprinted plans the standalone Preview & Execute screen offers: a DDL update and a
 * DML update of the selected connection. Blocking (Liquibase {@code update-sql} against the target):
 * call it from a {@code BackgroundTasks} lambda only.
 */
final class PreviewPlans {

  /** The operations this screen previews; promotion, data-fix selection and rollback have their own screens. */
  static final List<OperationType> OPERATIONS = List.of(OperationType.DDL_UPDATE, OperationType.DML_UPDATE);

  private static final String PROVISIONAL_SQL = "-- generating preview --";

  private final OperationPlanner operationPlanner;

  PreviewPlans(OperationPlanner operationPlanner) {
    this.operationPlanner = Objects.requireNonNull(operationPlanner, "operationPlanner is required");
  }

  OperationPlan plan(ConnectionId connectionId, OperationType operation) {
    Objects.requireNonNull(connectionId, "connectionId is required");
    Objects.requireNonNull(operation, "operation is required");
    if (operation == OperationType.DDL_UPDATE) {
      return operationPlanner.planUpdate(connectionId);
    }
    if (operation == OperationType.DML_UPDATE) {
      // The DML plan's fingerprint covers the SQL, so the SQL is generated first (DML tracking tables).
      String previewSql = operationPlanner.preview(operationPlanner.planDmlUpdate(connectionId, PROVISIONAL_SQL));
      return operationPlanner.planDmlUpdate(connectionId, previewSql);
    }
    throw new IllegalArgumentException("Not offered on Preview & Execute: " + operation);
  }
}
