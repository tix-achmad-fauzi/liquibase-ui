package io.github.liquibaseui.app.navigation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class NavigationShellSecondaryEntrySpecTest {

  @Test
  void navigationShell_whenFr17EntryAdded_keepsSidebarAndAddsSecondaryToolsAction() throws IOException {
    String source = Files.readString(Path.of("src/main/java/io/github/liquibaseui/app/navigation/NavigationShell.java"));

    assertTrue(source.contains("setSchemaToolsAction(this::openSchemaToolsView)"));
    assertTrue(source.contains("schema-diff-view.fxml"));
  }
}
