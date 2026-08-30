package io.github.liquibaseui.engine.jdbc;

import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.EngineType;

public class MysqlEngineAdapter implements RelationalEngineAdapter {

  @Override
  public EngineType engineType() {
    return EngineType.MYSQL;
  }

  @Override
  public String buildJdbcUrl(ConnectionEndpoint endpoint) {
    return "jdbc:mysql://" + endpoint.host() + ":" + endpoint.port() + "/" + endpoint.database();
  }
}
