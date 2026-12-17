package io.github.liquibaseui.engine.runtime;

import java.sql.Connection;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.DatabaseException;

/** Wraps an open JDBC connection in the matching Liquibase {@link Database}. */
@FunctionalInterface
public interface LiquibaseDatabaseOpener {

  Database open(Connection connection) throws DatabaseException;

  /** Liquibase's own engine detection from connection metadata. */
  static LiquibaseDatabaseOpener liquibase() {
    return connection -> DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
  }
}
