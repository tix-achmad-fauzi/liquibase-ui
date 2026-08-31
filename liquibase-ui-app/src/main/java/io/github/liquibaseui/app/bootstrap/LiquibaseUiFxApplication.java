package io.github.liquibaseui.app.bootstrap;

import io.github.liquibaseui.app.navigation.NavigationShell;
import io.github.liquibaseui.app.service.StartupStateService;
import io.github.liquibaseui.app.service.ThemeService;
import java.util.concurrent.ExecutorService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

public class LiquibaseUiFxApplication extends Application {

  private ConfigurableApplicationContext context;
  private ExecutorService executorService;
  private ThemeService themeService;

  @Override
  public void init() {
    context = new SpringApplicationBuilder(LiquibaseUiSpringApplication.class)
        .web(WebApplicationType.NONE)
        .headless(false)
        .run();
    executorService = context.getBean(ExecutorService.class);
    themeService = context.getBean(ThemeService.class);
  }

  @Override
  public void start(Stage stage) {
    NavigationShell shell = context.getBean(NavigationShell.class);
    StartupStateService startupStateService = context.getBean(StartupStateService.class);
    Scene scene = new Scene(shell, 1200, 800);
    themeService.applyInitialTheme(scene);
    stage.setTitle("Liquibase UI");
    stage.setScene(scene);
    stage.show();

    // Keep first frame responsive and run startup checks asynchronously.
    Platform.runLater(shell::showProjectStartView);
    executorService.submit(() -> {
      boolean driversAvailable = startupStateService.scanDrivers();
      Platform.runLater(() -> startupStateService.setDriversAvailable(driversAvailable));
    });
  }

  @Override
  public void stop() {
    if (executorService != null) {
      executorService.shutdownNow();
    }
    if (context != null) {
      context.close();
    }
  }
}
