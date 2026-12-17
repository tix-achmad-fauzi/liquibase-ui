package io.github.liquibaseui.engine.liquibase.preview;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.operation.OperationType;

@FunctionalInterface
public interface PreviewSqlGenerator {

  String generateUpdateSql(ConnectionId connectionId);

  default String generateUpdateSql(
      ConnectionId connectionId,
      OperationType operationType,
      String trackingTableName,
      String lockTableName
  ) {
    return generateUpdateSql(connectionId);
  }

  /**
   * Preview including the number of changesets a promotion applies ({@code DDL_PROMOTION} runs
   * update-count, so its preview must be update-count-sql for the same count).
   */
  default String generateUpdateSql(
      ConnectionId connectionId,
      OperationType operationType,
      String trackingTableName,
      String lockTableName,
      int eligibleCount
  ) {
    return generateUpdateSql(connectionId, operationType, trackingTableName, lockTableName);
  }
}
