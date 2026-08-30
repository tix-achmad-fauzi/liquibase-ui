package io.github.liquibaseui.engine.jdbc;

import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.EngineType;

public interface RelationalEngineAdapter {

  EngineType engineType();

  String buildJdbcUrl(ConnectionEndpoint endpoint);
}
