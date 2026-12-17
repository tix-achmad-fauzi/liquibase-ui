package io.github.liquibaseui.engine.runtime;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.sql.Driver;

/**
 * Instantiates a JDBC {@link Driver} from an isolated artifact class loader. The driver is used
 * directly through {@link Driver#connect}; it is never registered with {@code DriverManager}.
 */
final class IsolatedDriverLoader {

  private IsolatedDriverLoader() {
  }

  static Driver load(ClassLoader classLoader, String className) {
    if (className == null || className.isBlank()) {
      throw new CoreException(ErrorCode.DRIVER_INVALID, "JDBC driver class was not found in artifact metadata");
    }
    try {
      Object instance = Class.forName(className, true, classLoader).getDeclaredConstructor().newInstance();
      if (!(instance instanceof Driver driver)) {
        throw new CoreException(ErrorCode.DRIVER_INVALID, "Configured class is not a java.sql.Driver: " + className);
      }
      return driver;
    } catch (CoreException exception) {
      throw exception;
    } catch (ReflectiveOperationException | LinkageError exception) {
      throw new CoreException(ErrorCode.DRIVER_INVALID, "Failed to initialize driver: " + className, exception);
    }
  }
}
