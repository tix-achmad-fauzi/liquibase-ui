package io.github.liquibaseui.app.config;

import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppRuntimeConfiguration {

  @Bean(destroyMethod = "shutdownNow")
  public ExecutorService appExecutorService() {
    return Executors.newCachedThreadPool();
  }

  @Bean
  public Path appHomeDirectory() {
    return Path.of(System.getProperty("user.home"), ".liquibase-ui");
  }
}
