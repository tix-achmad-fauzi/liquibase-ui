package io.github.liquibaseui.engine.error;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.error.ErrorCode;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class ConnectionFailureClassifierTest {

  private final ConnectionFailureClassifier classifier = new ConnectionFailureClassifier();

  @Test
  void classify_whenAuthFailure_returnsAuthenticationFailed() {
    SQLException ex = new SQLException("invalid password", "28P01");
    assertThat(classifier.classify(ex)).isEqualTo(ErrorCode.AUTHENTICATION_FAILED);
  }

  @Test
  void classify_whenHostUnreachable_returnsHostUnreachable() {
    SQLException ex = new SQLException("connection refused", "08001");
    assertThat(classifier.classify(ex)).isEqualTo(ErrorCode.HOST_UNREACHABLE);
  }

  @Test
  void classify_whenDatabaseMissing_returnsDatabaseNotFound() {
    SQLException ex = new SQLException("unknown database demo", "42000");
    assertThat(classifier.classify(ex)).isEqualTo(ErrorCode.DATABASE_NOT_FOUND);
  }
}
