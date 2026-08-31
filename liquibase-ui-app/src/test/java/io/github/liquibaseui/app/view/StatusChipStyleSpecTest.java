package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class StatusChipStyleSpecTest {

  @Test
  void statusChipStyles_whenThemeAware_tokensKeepLabelReadabilityAndChipShape() throws IOException {
    String css = new String(
        StatusChipStyleSpecTest.class.getResourceAsStream("/css/app.css").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertTrue(css.contains(".sidebar-badge"));
    assertTrue(css.contains("-fx-background-radius: 999;"));
    assertTrue(css.contains("-fx-font-weight: bold;"));
    assertTrue(css.contains(".nav-item-badge"));
    assertTrue(css.contains(".overview-legend-chip"));
    assertTrue(css.contains("-fx-text-fill: -color-page-subtitle-text;"));
  }
}
