package io.github.liquibaseui.app.bootstrap;

import io.github.liquibaseui.app.navigation.NavigationShell;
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

  @Override
  public void init() {
    context = new SpringApplicationBuilder(LiquibaseUiSpringApplication.class)
        .web(WebApplicationType.NONE)
        .headless(false)
        .run();
    executorService = context.getBean(ExecutorService.class);
  }

  @Override
  public void start(Stage stage) {
    NavigationShell shell = context.getBean(NavigationShell.class);
    Scene scene = new Scene(shell, 1200, 800);
    stage.setTitle("Liquibase UI");
    stage.setScene(scene);
    stage.show();

    // Keep first frame responsive and run startup checks asynchronously.
    executorService.submit(() -> Platform.runLater(shell::showProjectStartView));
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
