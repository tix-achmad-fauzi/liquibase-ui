package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ChangelogsReadOnlySpecTest {

  @Test
  void changelogsView_remainsReadOnlyAfterAuthoringFeature() throws IOException {
    String fxml = new String(
        ChangelogsReadOnlySpecTest.class.getResourceAsStream("/fxml/changelogs-view.fxml").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertFalse(fxml.contains("onAction="));
    assertFalse(fxml.contains("<Button"));
  }
}
