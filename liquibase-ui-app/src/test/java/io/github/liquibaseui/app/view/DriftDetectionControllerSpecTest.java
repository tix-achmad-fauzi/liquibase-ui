package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class DriftDetectionControllerSpecTest {

  @Test
  void driftDetectionController_whenInspected_hasNoSchedulerOrBackgroundLoop() throws IOException {
    String source = Files.readString(Path.of("src/main/java/io/github/liquibaseui/app/view/DriftDetectionController.java"));

    assertFalse(source.contains("ScheduledExecutorService"));
    assertFalse(source.contains("Timeline"));
    assertFalse(source.contains("scheduleAtFixedRate"));
  }
}
