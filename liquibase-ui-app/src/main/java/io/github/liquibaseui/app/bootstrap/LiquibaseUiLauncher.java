package io.github.liquibaseui.app.bootstrap;

import javafx.application.Application;

public final class LiquibaseUiLauncher {

  private LiquibaseUiLauncher() {
  }

  public static void main(String[] args) {
    Application.launch(LiquibaseUiFxApplication.class, args);
  }
}
