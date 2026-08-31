package io.github.liquibaseui.engine.jdbc;

import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.EngineType;

public class H2EngineAdapter implements RelationalEngineAdapter {

  @Override
  public EngineType engineType() {
    return EngineType.H2;
  }

  @Override
  public String buildJdbcUrl(ConnectionEndpoint endpoint) {
    return "jdbc:h2:tcp://" + endpoint.host() + ":" + endpoint.port() + "/~/" + endpoint.database();
  }
}
