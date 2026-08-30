package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.Optional;

public interface ConnectionTester {

  ConnectionTestResult test(DatabaseConnection connection, char[] password);

  record ConnectionTestResult(boolean success, ErrorCode errorCode, String message) {

    public static ConnectionTestResult success(String message) {
      return new ConnectionTestResult(true, null, message);
    }

    public static ConnectionTestResult failure(ErrorCode errorCode, String message) {
      return new ConnectionTestResult(false, errorCode, message);
    }

    public Optional<ErrorCode> errorCodeOptional() {
      return Optional.ofNullable(errorCode);
    }
  }
}
