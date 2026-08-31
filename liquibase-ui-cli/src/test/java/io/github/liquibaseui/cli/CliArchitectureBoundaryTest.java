package io.github.liquibaseui.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class CliArchitectureBoundaryTest {

  @Test
  void cliSources_doNotDependOnJavafxOrAppModule() throws IOException {
    try (Stream<Path> stream = Files.walk(Path.of("src/main/java/io/github/liquibaseui/cli"))) {
      List<Path> javaFiles = stream
          .filter(path -> path.toString().endsWith(".java"))
          .toList();
      for (Path javaFile : javaFiles) {
        String source = Files.readString(javaFile);
        assertFalse(source.contains("import javafx."), "CLI source imports JavaFX: " + javaFile);
        assertFalse(source.contains("import io.github.liquibaseui.app."), "CLI source imports app module: " + javaFile);
      }
    }
  }
}
