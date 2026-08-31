package io.github.liquibaseui.engine.jdbc;

import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.EngineType;

public class SqlServerEngineAdapter implements RelationalEngineAdapter {

  @Override
  public EngineType engineType() {
    return EngineType.SQLSERVER;
  }

  @Override
  public String buildJdbcUrl(ConnectionEndpoint endpoint) {
    return "jdbc:sqlserver://" + endpoint.host() + ":" + endpoint.port() + ";databaseName=" + endpoint.database();
  }
}
