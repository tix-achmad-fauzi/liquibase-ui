package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SchemaDiffViewSpecTest {

  @Test
  void schemaDiffView_whenLoaded_exposesDiffAndGenerateActions() throws IOException {
    String fxml = new String(
        SchemaDiffViewSpecTest.class.getResourceAsStream("/fxml/schema-diff-view.fxml").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertTrue(fxml.contains("onAction=\"#runDiffAction\""));
    assertTrue(fxml.contains("onAction=\"#planGenerateChangelogAction\""));
    assertTrue(fxml.contains("onAction=\"#generateChangelogAction\""));
  }
}
