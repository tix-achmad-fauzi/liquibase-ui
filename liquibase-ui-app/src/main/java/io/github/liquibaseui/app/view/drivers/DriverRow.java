package io.github.liquibaseui.app.view.drivers;

import java.util.Locale;
import java.util.Optional;

/**
 * One row of the driver inventory grid: a JAR found in {@code <data-dir>/drivers} or
 * {@code <data-dir>/extensions}. Everything the browser shows besides file metadata is resolved
 * from i18n keys; engine warning text never reaches the browser.
 *
 * @param fileName      JAR file name (the directories are shown once above the grid)
 * @param kind          driver or extension directory
 * @param coordinates   artifact coordinates as the registry identifies the JAR
 * @param version       manifest {@code Implementation-Version}, if present
 * @param detectedClass JDBC driver class from {@code META-INF/services/java.sql.Driver}, if any
 * @param sha256        hex SHA-256 of the JAR
 * @param status        loaded, loaded with a warning, or invalid
 * @param warningKey    i18n key of the warning, if any
 */
record DriverRow(
    String fileName,
    Kind kind,
    String coordinates,
    Optional<String> version,
    Optional<String> detectedClass,
    String sha256,
    Status status,
    Optional<String> warningKey
) {

  /** Which operator-managed directory the JAR came from. */
  enum Kind {
    DRIVER,
    EXTENSION;

    String labelKey() {
      return "drivers.kind." + name().toLowerCase(Locale.ROOT);
    }
  }

  /** Scan outcome shown as a status badge. */
  enum Status {
    LOADED,
    WARNING,
    INVALID;

    String labelKey() {
      return "drivers.status." + name().toLowerCase(Locale.ROOT);
    }
  }
}
