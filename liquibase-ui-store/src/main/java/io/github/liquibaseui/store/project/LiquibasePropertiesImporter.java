package io.github.liquibaseui.store.project;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

final class LiquibasePropertiesImporter {

  private static final Pattern SECRET_LIKE_KEY = Pattern.compile(
      ".*(password|passwd|secret|token|private[_-]?key|passphrase).*",
      Pattern.CASE_INSENSITIVE
  );

  private static final Set<String> SUPPORTED_KEYS = Set.of(
      "url",
      "username",
      "changelogfile",
      "driver",
      "classpath",
      "defaultschemaname"
  );

  ImportData parse(Path propertiesPath) {
    Objects.requireNonNull(propertiesPath, "propertiesPath is required");
    Properties properties = new Properties();
    try (InputStream inputStream = Files.newInputStream(propertiesPath, StandardOpenOption.READ)) {
      properties.load(inputStream);
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to read liquibase properties: " + propertiesPath, exception);
    }

    Map<String, String> mapped = new LinkedHashMap<>();
    List<String> unsupportedKeys = new ArrayList<>();
    List<String> skippedSecretKeys = new ArrayList<>();

    for (String key : properties.stringPropertyNames()) {
      String value = properties.getProperty(key);
      if (value == null || value.trim().isEmpty()) {
        continue;
      }
      if (SECRET_LIKE_KEY.matcher(key).matches()) {
        skippedSecretKeys.add(key);
        continue;
      }
      String canonicalKey = canonicalKey(key);
      if (!SUPPORTED_KEYS.contains(canonicalKey)) {
        unsupportedKeys.add(key);
        continue;
      }
      mapped.put(canonicalKey, value.trim());
    }

    return new ImportData(
        Optional.ofNullable(mapped.get("url")),
        Optional.ofNullable(mapped.get("username")),
        Optional.ofNullable(mapped.get("changelogfile")),
        Optional.ofNullable(mapped.get("driver")),
        Optional.ofNullable(mapped.get("classpath")),
        Optional.ofNullable(mapped.get("defaultschemaname")),
        List.copyOf(unsupportedKeys),
        List.copyOf(skippedSecretKeys)
    );
  }

  private static String canonicalKey(String key) {
    String normalized = Objects.requireNonNull(key, "key is required").trim().toLowerCase(Locale.ROOT);
    if (normalized.startsWith("liquibase.command.")) {
      normalized = normalized.substring("liquibase.command.".length());
    } else if (normalized.startsWith("liquibase.")) {
      normalized = normalized.substring("liquibase.".length());
    }
    return normalized.replace("-", "").replace("_", "");
  }

  record ImportData(
      Optional<String> url,
      Optional<String> username,
      Optional<String> changelogFile,
      Optional<String> driver,
      Optional<String> classpath,
      Optional<String> defaultSchemaName,
      List<String> unsupportedKeys,
      List<String> skippedSecretKeys
  ) {
    ImportData {
      url = url == null ? Optional.empty() : url;
      username = username == null ? Optional.empty() : username;
      changelogFile = changelogFile == null ? Optional.empty() : changelogFile;
      driver = driver == null ? Optional.empty() : driver;
      classpath = classpath == null ? Optional.empty() : classpath;
      defaultSchemaName = defaultSchemaName == null ? Optional.empty() : defaultSchemaName;
      unsupportedKeys = List.copyOf(Objects.requireNonNull(unsupportedKeys, "unsupportedKeys are required"));
      skippedSecretKeys = List.copyOf(Objects.requireNonNull(skippedSecretKeys, "skippedSecretKeys are required"));
    }
  }
}
