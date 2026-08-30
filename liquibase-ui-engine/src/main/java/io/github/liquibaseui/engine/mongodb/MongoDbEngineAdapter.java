package io.github.liquibaseui.engine.mongodb;

import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.Objects;

public class MongoDbEngineAdapter {

  public EngineType engineType() {
    return EngineType.MONGODB;
  }

  public String connectionString(DatabaseConnection connection) {
    DatabaseConnection validated = validatedMongoConnection(connection);
    return validated.endpoint()
        .connectionStringOptional()
        .orElseThrow(() -> new CoreException(
            ErrorCode.VALIDATION_FAILED,
            "MongoDB connection string is required"
        ));
  }

  public String databaseName(DatabaseConnection connection) {
    return validatedMongoConnection(connection).endpoint().database();
  }

  public boolean supportsRollbackByTag() {
    return false;
  }

  public boolean supportsRollbackByCount() {
    return false;
  }

  public boolean supportsRollbackByDate() {
    return false;
  }

  public boolean supportsLockInspection() {
    return true;
  }

  private static DatabaseConnection validatedMongoConnection(DatabaseConnection connection) {
    Objects.requireNonNull(connection, "connection is required");
    if (connection.engine() != EngineType.MONGODB) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Connection is not a MongoDB engine");
    }
    return connection;
  }
}
