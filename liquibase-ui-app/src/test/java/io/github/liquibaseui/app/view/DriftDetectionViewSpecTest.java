package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class DriftDetectionViewSpecTest {

  @Test
  void driftDetectionView_whenLoaded_requiresExplicitManualAction() throws IOException {
    String fxml = new String(
        DriftDetectionViewSpecTest.class.getResourceAsStream("/fxml/drift-detection-view.fxml").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertTrue(fxml.contains("onAction=\"#detectDriftAction\""));
    assertTrue(fxml.contains("Run drift detection"));
  }
}
