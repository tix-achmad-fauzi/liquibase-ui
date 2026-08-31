package io.github.liquibaseui.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LiquibaseUiCliApplicationTest {

  @Test
  void run_whenStatusCommand_returnsScriptableDeployedState() {
    var response = LiquibaseUiCliApplication.run(new String[]{"status"});

    assertTrue(response.success());
    assertEquals("DEPLOYED", response.state());
  }

  @Test
  void run_whenPromoteCommand_returnsGateBlockedState() {
    var response = LiquibaseUiCliApplication.run(new String[]{"promote"});

    assertTrue(response.success());
    assertEquals("BLOCKED_BY_GATE", response.state());
  }

  @Test
  void run_whenUnknownCommand_returnsFailureResult() {
    var response = LiquibaseUiCliApplication.run(new String[]{"invalid"});

    assertFalse(response.success());
    assertEquals("UNKNOWN_COMMAND", response.state());
  }
}
