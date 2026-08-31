package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FirstLaunchViewSpecTest {

  @Test
  void firstLaunchView_whenLoaded_containsRequiredKeyboardAndActionBindings() throws IOException {
    String fxml = new String(
        FirstLaunchViewSpecTest.class.getResourceAsStream("/fxml/first-launch-view.fxml").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertTrue(fxml.contains("onAction=\"#openProjectAction\""));
    assertTrue(fxml.contains("onAction=\"#importLiquibasePropertiesAction\""));
    assertTrue(fxml.contains("onAction=\"#rescanDriversAction\""));
    assertTrue(fxml.contains("onAction=\"#copyDriverCoordinate\""));
    assertTrue(fxml.contains("onAction=\"#copyProjectPathExample\""));
    assertTrue(fxml.contains("onAction=\"#copyRankOrderExample\""));
  }
}
