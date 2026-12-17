package io.github.liquibaseui.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * AC24: Liquibase is the only writer of its tracking tables. No production source in any module
 * contains SQL that reads or writes {@code DATABASECHANGELOG*} directly; everything goes through
 * Liquibase commands and services.
 */
class TrackingTableAccessGuardTest {

  private static final Pattern DIRECT_SQL = Pattern.compile(
      "(?i)\\b(insert\\s+into|update|delete\\s+from|truncate(\\s+table)?|from|join|alter\\s+table|drop\\s+table)"
          + "\\s+[\\w.\"`\\[\\]\\\\]*databasechangelog");

  @Test
  void productionSources_neverEmbedSqlAgainstTrackingTables() throws IOException {
    List<String> violations = new ArrayList<>();
    for (String module : List.of("liquibase-ui-core", "liquibase-ui-engine", "liquibase-ui-store", "liquibase-ui-app",
        "liquibase-ui-cli")) {
      Path sources = Path.of("..", module, "src", "main", "java");
      if (!Files.isDirectory(sources)) {
        continue;
      }
      try (Stream<Path> files = Files.walk(sources)) {
        for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
          String source = Files.readString(file);
          if (DIRECT_SQL.matcher(source).find()) {
            violations.add(file.toString());
          }
        }
      }
    }
    assertThat(Path.of("..", "liquibase-ui-engine", "src", "main", "java")).isDirectory();
    assertThat(violations).as("direct SQL against Liquibase tracking tables").isEmpty();
  }
}
