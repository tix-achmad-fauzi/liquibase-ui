package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ChangesetAuthoringViewSpecTest {

  @Test
  void changesetAuthoringView_whenLoaded_exposesWizardActions() throws IOException {
    String fxml = new String(
        ChangesetAuthoringViewSpecTest.class.getResourceAsStream("/fxml/changeset-authoring-view.fxml").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertTrue(fxml.contains("onAction=\"#nextStepAction\""));
    assertTrue(fxml.contains("onAction=\"#backStepAction\""));
    assertTrue(fxml.contains("onAction=\"#generateAction\""));
  }
}
