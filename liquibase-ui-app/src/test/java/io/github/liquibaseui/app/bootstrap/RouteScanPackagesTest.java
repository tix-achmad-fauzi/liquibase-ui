package io.github.liquibaseui.app.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.annotation.EnableVaadin;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

/**
 * Vaadin registers {@code @Route} classes only from its scan packages. A view outside them works in
 * browserless tests but is not a route in the running server, so guard the scan root here.
 */
class RouteScanPackagesTest {

  @Test
  void everyRouteClass_isInsideVaadinScanPackages() {
    List<String> scanPackages = Arrays.asList(LiquibaseUiApplication.class.getAnnotation(EnableVaadin.class).value());
    ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
    scanner.addIncludeFilter(new AnnotationTypeFilter(Route.class));

    List<String> routeClasses = scanner.findCandidateComponents("io.github.liquibaseui").stream()
        .map(BeanDefinition::getBeanClassName)
        .toList();

    assertThat(routeClasses).contains(
        "io.github.liquibaseui.app.view.login.LoginView",
        "io.github.liquibaseui.app.view.setup.SetupView"
    );
    assertThat(routeClasses).allSatisfy(className ->
        assertThat(scanPackages).anySatisfy(scanPackage -> assertThat(className).startsWith(scanPackage + ".")));
  }
}
