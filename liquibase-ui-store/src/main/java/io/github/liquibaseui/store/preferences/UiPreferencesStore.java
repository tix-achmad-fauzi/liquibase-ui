package io.github.liquibaseui.store.preferences;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;

public class UiPreferencesStore {

  private static final String FILE_NAME = "ui-preferences.properties";
  private static final String THEME_KEY = "theme";

  private final Path preferencesFile;

  public UiPreferencesStore() {
    this(Path.of(System.getProperty("user.home"), ".liquibase-ui"));
  }

  public UiPreferencesStore(Path appHome) {
    Objects.requireNonNull(appHome, "appHome is required");
    this.preferencesFile = appHome.toAbsolutePath().normalize().resolve(FILE_NAME);
  }

  public synchronized Optional<String> loadTheme() {
    Properties properties = loadProperties();
    String value = properties.getProperty(THEME_KEY);
    if (value == null || value.trim().isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(value.trim());
  }

  public synchronized void saveTheme(String themeId) {
    Objects.requireNonNull(themeId, "themeId is required");
    String normalized = themeId.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException("themeId must not be empty");
    }
    Properties properties = loadProperties();
    properties.setProperty(THEME_KEY, normalized);
    saveProperties(properties);
  }

  private Properties loadProperties() {
    Properties properties = new Properties();
    if (!Files.exists(preferencesFile)) {
      return properties;
    }
    try (InputStream in = Files.newInputStream(preferencesFile, StandardOpenOption.READ)) {
      properties.load(in);
      return properties;
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to read UI preferences from " + preferencesFile, exception);
    }
  }

  private void saveProperties(Properties properties) {
    try {
      Files.createDirectories(preferencesFile.getParent());
      try (OutputStream out = Files.newOutputStream(
          preferencesFile,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE
      )) {
        properties.store(out, "Liquibase UI preferences");
      }
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to write UI preferences to " + preferencesFile, exception);
    }
  }
}
