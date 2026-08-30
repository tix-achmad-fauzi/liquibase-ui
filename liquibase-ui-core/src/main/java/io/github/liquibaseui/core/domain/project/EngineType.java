package io.github.liquibaseui.core.domain.project;

public enum EngineType {
  POSTGRESQL,
  MYSQL,
  MARIADB,
  MONGODB;

  public boolean supportsJdbc() {
    return this != MONGODB;
  }
}
