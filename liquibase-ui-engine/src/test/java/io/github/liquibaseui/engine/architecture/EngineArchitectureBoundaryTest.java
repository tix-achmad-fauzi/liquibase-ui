package io.github.liquibaseui.engine.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** AC23: the engine adapters have no UI, Spring Security or web dependency and never reach the app. */
class EngineArchitectureBoundaryTest {

  private static final List<String> FORBIDDEN = List.of(
      "import javafx.",
      "import com.vaadin.",
      "import org.springframework.security.",
      "import io.github.liquibaseui.app.",
      "@RestController",
      "@Controller"
  );

  @Test
  void engineSources_doNotDependOnJavafxVaadinSpringSecurityOrAppModule() throws IOException {
    Path sourceRoot = Path.of("src/main/java/io/github/liquibaseui/engine");
    assertThat(Files.isDirectory(sourceRoot)).isTrue();
    try (Stream<Path> stream = Files.walk(sourceRoot)) {
      List<Path> javaFiles = stream
          .filter(path -> path.toString().endsWith(".java"))
          .toList();
      assertThat(javaFiles).isNotEmpty();
      for (Path javaFile : javaFiles) {
        String source = Files.readString(javaFile);
        for (String forbidden : FORBIDDEN) {
          assertThat(source)
              .as("Forbidden dependency in " + javaFile + ": " + forbidden)
              .doesNotContain(forbidden);
        }
      }
    }
  }
}
