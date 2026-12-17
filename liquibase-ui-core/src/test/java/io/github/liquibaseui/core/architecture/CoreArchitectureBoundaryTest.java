package io.github.liquibaseui.core.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class CoreArchitectureBoundaryTest {

  /** AC23: core is Spring-, Vaadin- and JavaFX-free and knows no adapter module. */
  private static final List<String> FORBIDDEN_IMPORT_PREFIXES = List.of(
      "import javafx.",
      "import com.vaadin.",
      "import org.springframework.security.",
      "import org.springframework.",
      "import liquibase.",
      "import org.h2.",
      "import io.github.liquibaseui.engine.",
      "import io.github.liquibaseui.store.",
      "import io.github.liquibaseui.app."
  );

  @Test
  void coreSources_shouldNotDependOnJavafx() throws IOException {
    try (Stream<Path> stream = Files.walk(Path.of("src/main/java/io/github/liquibaseui/core"))) {
      List<Path> javaFiles = stream
          .filter(path -> path.toString().endsWith(".java"))
          .toList();
      for (Path javaFile : javaFiles) {
        String source = Files.readString(javaFile);
        assertThat(source)
            .as("Forbidden JavaFX dependency in " + javaFile)
            .doesNotContain("import javafx.");
      }
    }
  }

  @Test
  void coreSources_shouldNotDependOnUiOrInfrastructureModules() throws IOException {
    Path sourceRoot = Path.of("src/main/java/io/github/liquibaseui/core");
    assertThat(Files.exists(sourceRoot)).isTrue();

    try (Stream<Path> stream = Files.walk(sourceRoot)) {
      List<Path> javaFiles = stream
          .filter(path -> path.toString().endsWith(".java"))
          .toList();

      for (Path javaFile : javaFiles) {
        String source = Files.readString(javaFile);
        for (String forbiddenImport : FORBIDDEN_IMPORT_PREFIXES) {
          assertThat(source)
              .as("Forbidden dependency in " + javaFile + ": " + forbiddenImport)
              .doesNotContain(forbiddenImport);
        }
      }
    }
  }
}
