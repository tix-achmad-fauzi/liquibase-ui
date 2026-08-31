package io.github.liquibaseui.core.domain.project;

public enum EngineType {
  POSTGRESQL(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_HOST_PORT, 5432, true)),
  MYSQL(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_HOST_PORT, 3306, true)),
  MARIADB(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_HOST_PORT, 3306, true)),
  ORACLE(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_HOST_PORT, 1521, true)),
  SQLSERVER(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_HOST_PORT, 1433, true)),
  SQLITE(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_URL_ONLY, 0, false)),
  H2(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_HOST_PORT, 9092, true)),
  COCKROACHDB(new EngineCapabilities(EngineCapabilities.ConnectionStyle.JDBC_HOST_PORT, 26257, true)),
  MONGODB(new EngineCapabilities(EngineCapabilities.ConnectionStyle.CONNECTION_STRING, 27017, false));

  private final EngineCapabilities capabilities;

  EngineType(EngineCapabilities capabilities) {
    this.capabilities = capabilities;
  }

  public boolean supportsJdbc() {
    return capabilities.supportsJdbc();
  }

  public EngineCapabilities capabilities() {
    return capabilities;
  }
}
