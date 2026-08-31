package io.github.liquibaseui.app.navigation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SidebarProjectCardSpecTest {

  @Test
  void sidebarBadges_whenFr16StylingApplied_useGrayBranchAndOrangeUncommittedPills() throws IOException {
    String appCss = new String(
        SidebarProjectCardSpecTest.class.getResourceAsStream("/css/app.css").readAllBytes(),
        StandardCharsets.UTF_8
    );
    String lightThemeCss = new String(
        SidebarProjectCardSpecTest.class.getResourceAsStream("/css/theme-light.css").readAllBytes(),
        StandardCharsets.UTF_8
    );
    String darkThemeCss = new String(
        SidebarProjectCardSpecTest.class.getResourceAsStream("/css/theme-dark.css").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertTrue(appCss.contains(".sidebar-badge-branch"));
    assertTrue(appCss.contains("-fx-background-color: -color-badge-branch-bg;"));
    assertTrue(appCss.contains("-fx-text-fill: -color-badge-branch-text;"));
    assertTrue(appCss.contains(".sidebar-badge-uncommitted"));
    assertTrue(appCss.contains("-fx-background-color: -color-badge-uncommitted-bg;"));
    assertTrue(lightThemeCss.contains("-color-badge-branch-bg: #d1d5db;"));
    assertTrue(lightThemeCss.contains("-color-badge-uncommitted-bg: #f59e0b;"));
    assertTrue(darkThemeCss.contains("-color-badge-branch-bg: #334155;"));
    assertTrue(darkThemeCss.contains("-color-badge-uncommitted-bg: #d97706;"));
  }
}
