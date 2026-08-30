package io.github.liquibaseui.engine.liquibase.preview;

import io.github.liquibaseui.core.domain.project.ConnectionId;

@FunctionalInterface
public interface PreviewSqlGenerator {

  String generateUpdateSql(ConnectionId connectionId);
}
