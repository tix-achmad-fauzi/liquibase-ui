package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ConnectionsViewSpecTest {

  @Test
  void connectionsView_whenLoaded_containsImportLiquibasePropertiesAction() throws IOException {
    String fxml = new String(
        ConnectionsViewSpecTest.class.getResourceAsStream("/fxml/connections-view.fxml").readAllBytes(),
        StandardCharsets.UTF_8
    );

    assertTrue(fxml.contains("onAction=\"#importLiquibasePropertiesAction\""));
    assertTrue(fxml.contains("%connections.importProperties"));
    assertTrue(fxml.contains("<HBox"));
    assertTrue(fxml.contains("fx:id=\"connectionListView\""));
    assertTrue(fxml.contains("text=\"Connection details\""));
    assertTrue(fxml.contains("fx:id=\"sshTunnelEnabledToggle\""));
    assertTrue(fxml.contains("fx:id=\"sshTunnelDetailPane\""));
  }
}
