package io.github.liquibaseui.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** AC23: the CLI has no UI, web or app-module dependency. */
class CliArchitectureBoundaryTest {

  private static final List<String> FORBIDDEN = List.of(
      "import javafx.",
      "import com.vaadin.",
      "import org.springframework.security.",
      "import io.github.liquibaseui.app.",
      "@RestController",
      "@Controller"
  );

  @Test
  void cliSources_doNotDependOnJavafxVaadinSpringSecurityOrAppModule() throws IOException {
    try (Stream<Path> stream = Files.walk(Path.of("src/main/java/io/github/liquibaseui/cli"))) {
      List<Path> javaFiles = stream
          .filter(path -> path.toString().endsWith(".java"))
          .toList();
      for (Path javaFile : javaFiles) {
        String source = Files.readString(javaFile);
        for (String forbidden : FORBIDDEN) {
          assertFalse(source.contains(forbidden), "CLI source uses " + forbidden + ": " + javaFile);
        }
      }
    }
  }
}
