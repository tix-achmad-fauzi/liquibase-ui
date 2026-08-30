package io.github.liquibaseui.app.config;

import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.service.ProjectService;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import io.github.liquibaseui.store.project.ProjectDescriptorRepository;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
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

  @Bean
  public ResourceBundle uiMessages() {
    return ResourceBundle.getBundle("i18n.messages", Locale.ENGLISH);
  }

  @Bean
  public ProjectRepository projectRepository(Path appHomeDirectory) {
    return new ProjectDescriptorRepository(appHomeDirectory);
  }

  @Bean
  public ProjectService projectService(ProjectRepository projectRepository) {
    return new ProjectService(projectRepository);
  }

  @Bean
  public ArtifactRegistry artifactRegistry() {
    return new FileSystemArtifactRegistry();
  }
}
