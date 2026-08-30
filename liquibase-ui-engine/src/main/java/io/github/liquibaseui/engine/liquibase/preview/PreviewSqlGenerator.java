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
}
