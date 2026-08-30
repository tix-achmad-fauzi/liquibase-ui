package io.github.liquibaseui.core.error;

import java.util.Objects;

public class CoreException extends RuntimeException {

  private final ErrorCode code;

  public CoreException(ErrorCode code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code is required");
  }

  public CoreException(ErrorCode code, String message, Throwable cause) {
    super(message, cause);
    this.code = Objects.requireNonNull(code, "code is required");
  }

  public ErrorCode getCode() {
    return code;
  }
}
