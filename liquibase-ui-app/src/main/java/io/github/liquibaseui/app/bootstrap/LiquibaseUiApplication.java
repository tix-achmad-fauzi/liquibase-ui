package io.github.liquibaseui.app.bootstrap;

import com.vaadin.flow.spring.annotation.EnableVaadin;
import io.github.liquibaseui.app.config.LiquibaseUiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Servlet entry point: Spring Boot with embedded Tomcat serving the Vaadin UI (ADR-028).
 *
 * <p>Only {@code io.github.liquibaseui.app} is component-scanned; core, engine and store classes are
 * wired explicitly in {@code app.config}.
 *
 * <p>{@code @EnableVaadin} names the same root for Vaadin's {@code @Route} scan. Without it Vaadin
 * scans only the Spring Boot auto-configuration package ({@code app.bootstrap}), so views in
 * {@code app.view.*} would not be routes in the running server.
 */
@SpringBootApplication(scanBasePackages = LiquibaseUiApplication.APP_PACKAGE)
@EnableVaadin(LiquibaseUiApplication.APP_PACKAGE)
@EnableConfigurationProperties(LiquibaseUiProperties.class)
public class LiquibaseUiApplication {

  public static final String APP_PACKAGE = "io.github.liquibaseui.app";

  public static void main(String[] args) {
    SpringApplication.run(LiquibaseUiApplication.class, args);
  }
}
