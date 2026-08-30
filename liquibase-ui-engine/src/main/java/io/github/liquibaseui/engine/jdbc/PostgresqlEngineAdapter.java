package io.github.liquibaseui.engine.jdbc;

import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.EngineType;

public class PostgresqlEngineAdapter implements RelationalEngineAdapter {

  @Override
  public EngineType engineType() {
    return EngineType.POSTGRESQL;
  }

  @Override
  public String buildJdbcUrl(ConnectionEndpoint endpoint) {
    return "jdbc:postgresql://" + endpoint.host() + ":" + endpoint.port() + "/" + endpoint.database();
  }
}
