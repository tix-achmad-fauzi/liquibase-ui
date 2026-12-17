package io.github.liquibaseui.engine.runtime;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Maps runtime failures to typed {@link CoreException}s. A {@link SQLException} anywhere in the cause
 * chain goes through {@link ConnectionFailureClassifier}. Messages are redacted (URL user-info,
 * {@code password=}-style pairs) and the raw driver exception is not attached as cause, so its
 * unredacted text cannot reach logs or the browser.
 */
final class ConnectionFailures {

  private final ConnectionFailureClassifier classifier;

  ConnectionFailures(ConnectionFailureClassifier classifier) {
    this.classifier = Objects.requireNonNull(classifier, "classifier is required");
  }

  CoreException map(String action, Throwable failure) {
    if (failure instanceof CoreException coreException) {
      return coreException;
    }
    SQLException sqlException = findSqlException(failure);
    if (sqlException != null) {
      ErrorCode code = classifier.classify(sqlException);
      String state = sqlException.getSQLState() == null ? "" : " [SQLState " + sqlException.getSQLState() + "]";
      return new CoreException(code, redact(action + " failed: " + text(sqlException) + state));
    }
    return new CoreException(
        ErrorCode.UNEXPECTED_ENGINE_ERROR,
        redact(action + " failed: " + failure.getClass().getSimpleName() + ": " + text(failure))
    );
  }

  static String redact(String message) {
    return RedactionSanitizer.redact(message);
  }

  private static SQLException findSqlException(Throwable failure) {
    Throwable current = failure;
    int depth = 0;
    while (current != null && depth++ < 16) {
      if (current instanceof SQLException sqlException) {
        return sqlException;
      }
      current = current.getCause();
    }
    return null;
  }

  private static String text(Throwable failure) {
    return failure.getMessage() == null ? "(no message)" : failure.getMessage();
  }
}
