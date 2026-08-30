package io.github.liquibaseui.engine.error;

import io.github.liquibaseui.core.error.ErrorCode;
import java.sql.SQLException;
import java.util.Locale;

public class ConnectionFailureClassifier {

  public ErrorCode classify(SQLException exception) {
    String sqlState = exception.getSQLState();
    String message = exception.getMessage() == null ? "" : exception.getMessage().toLowerCase(Locale.ROOT);

    if (sqlState != null) {
      if (sqlState.startsWith("28") || "28000".equals(sqlState)) {
        return ErrorCode.AUTHENTICATION_FAILED;
      }
      if ("3D000".equals(sqlState) || "42000".equals(sqlState) && message.contains("unknown database")) {
        return ErrorCode.DATABASE_NOT_FOUND;
      }
      if (sqlState.startsWith("08")) {
        return ErrorCode.HOST_UNREACHABLE;
      }
    }

    if (message.contains("unknown database") || message.contains("database") && message.contains("does not exist")) {
      return ErrorCode.DATABASE_NOT_FOUND;
    }
    if (message.contains("connection refused")
        || message.contains("could not connect")
        || message.contains("timeout")
        || message.contains("host unreachable")) {
      return ErrorCode.HOST_UNREACHABLE;
    }

    return ErrorCode.UNEXPECTED_ENGINE_ERROR;
  }
}
