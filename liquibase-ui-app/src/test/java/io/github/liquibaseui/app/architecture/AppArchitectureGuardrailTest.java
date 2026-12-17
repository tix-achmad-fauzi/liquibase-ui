package io.github.liquibaseui.app.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavDestination;
import io.github.liquibaseui.app.navigation.NavGroup;
import io.github.liquibaseui.app.navigation.NavPlacement;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.view.login.LoginView;
import io.github.liquibaseui.app.view.setup.SetupView;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class AppArchitectureGuardrailTest {

  private static final Path REPOSITORY_ROOT = Path.of("..");
  private static final Path APP_MAIN_SOURCES = Path.of("src/main/java/io/github/liquibaseui/app");

  private static final Pattern ENGINE_ENUM_BRANCHING = Pattern.compile("==\\s*EngineType\\.|!=\\s*EngineType\\.");
  private static final Pattern ENGINE_SWITCH = Pattern.compile("switch\\s*\\([^\\)]*engine[^\\)]*\\)", Pattern.CASE_INSENSITIVE);

  /** docs/v8 AC-V8-6: views style through CSS classes, never inline styles or colors. */
  @Test
  void viewsAndComponents_setNoInlineStyles() throws IOException {
    Pattern inline = Pattern.compile("\\.getStyle\\(\\)|\\.setStyle\\(|setAttribute\\(\\s*\"style\"");
    try (Stream<Path> stream = Files.walk(APP_MAIN_SOURCES)) {
      List<Path> offenders = stream
          .filter(path -> path.toString().endsWith(".java"))
          .filter(path -> {
            try {
              return inline.matcher(Files.readString(path)).find();
            } catch (IOException failure) {
              throw new java.io.UncheckedIOException(failure);
            }
          })
          .toList();

      assertEquals(List.of(), offenders, "use CSS classes from liquibase-ui.css, not inline styles");
    }
  }

  /** docs/v8 AC-V8-7: views, shared UI components and the shell stay small; split before 250 lines. */
  @Test
  void viewsUiAndLayout_stayWithin250Lines() throws IOException {
    int limit = 250;
    List<String> offenders = new java.util.ArrayList<>();
    for (String folder : List.of("view", "ui", "layout")) {
      try (Stream<Path> stream = Files.walk(APP_MAIN_SOURCES.resolve(folder))) {
        for (Path path : stream.filter(file -> file.toString().endsWith(".java")).toList()) {
          long lines = Files.readAllLines(path).size();
          if (lines > limit) {
            offenders.add(path.getFileName() + " has " + lines + " lines");
          }
        }
      }
    }
    assertEquals(List.of(), offenders, "split classes over " + limit + " lines along their sections");
  }

  @Test
  void appSourcesAndResources_doNotUseJavafx() throws IOException {
    for (Path root : List.of(APP_MAIN_SOURCES, Path.of("src/main/resources"))) {
      try (Stream<Path> stream = Files.walk(root)) {
        List<Path> offenders = stream
            .filter(Files::isRegularFile)
            .filter(path -> path.toString().endsWith(".fxml")
                || (path.toString().endsWith(".java") && sourceContains(path, "import javafx.")))
            .toList();

        assertEquals(List.of(), offenders, "JavaFX was removed in v7 (ADR-028)");
      }
    }
  }

  @Test
  void exactlyOneAppLayoutSubclass_isMainLayout() throws IOException {
    List<Class<?>> layouts = appClasses().stream()
        .filter(type -> AppLayout.class.isAssignableFrom(type) && type != AppLayout.class)
        .toList();

    assertEquals(List.of(MainLayout.class), layouts, "v7 has a single AppLayout (TECH §7.3)");
  }

  @Test
  void navigationRegistry_containsCompleteMetadataForAllDestinations() throws IOException {
    List<NavDestination> destinations = NavigationRegistry.destinations();
    Properties messages = messages();

    assertEquals(15, destinations.size());
    assertEquals(14, destinations.stream().filter(value -> value.placement() == NavPlacement.SIDEBAR).count());
    assertEquals(destinations.size(), destinations.stream().map(NavDestination::id).distinct().count());
    assertEquals(destinations.size(), destinations.stream().map(NavDestination::viewClass).distinct().count());
    for (NavGroup group : NavGroup.values()) {
      assertTrue(messages.containsKey(group.labelKey()), group.labelKey());
    }
    for (NavDestination destination : destinations) {
      assertTrue(messages.containsKey(destination.labelKey()), destination.labelKey());
      assertTrue(messages.containsKey(destination.subtitleKey()), destination.subtitleKey());
      destination.mockupRef().ifPresent(mockup ->
          assertTrue(Files.isRegularFile(REPOSITORY_ROOT.resolve(mockup)), "mockup exists: " + mockup));
    }
  }

  @Test
  void registryViews_agreeWithTheirRouteLayoutAndSecurityAnnotation() {
    for (NavDestination destination : NavigationRegistry.destinations()) {
      Class<?> view = destination.viewClass();
      Route route = view.getAnnotation(Route.class);
      assertNotNull(route, "@Route on " + view.getSimpleName());
      assertEquals(MainLayout.class, route.layout(), "layout of " + view.getSimpleName());
      RolesAllowed rolesAllowed = view.getAnnotation(RolesAllowed.class);
      boolean permitAll = view.isAnnotationPresent(PermitAll.class);
      if (destination.requiredRole().isPresent()) {
        assertNotNull(rolesAllowed, "@RolesAllowed on " + view.getSimpleName());
        assertEquals(List.of(destination.requiredRole().orElseThrow().name()), List.of(rolesAllowed.value()));
        assertFalse(permitAll, "@PermitAll must not widen " + view.getSimpleName());
      } else {
        assertTrue(permitAll, "@PermitAll on " + view.getSimpleName());
        assertEquals(null, rolesAllowed, "no @RolesAllowed on " + view.getSimpleName());
      }
    }
  }

  @Test
  void everyRoute_isInTheRegistryOrIsLoginOrSetup() throws IOException {
    Set<Class<?>> routes = appClasses().stream()
        .filter(type -> type.isAnnotationPresent(Route.class))
        .collect(Collectors.toSet());
    Set<Class<?>> registered = NavigationRegistry.destinations().stream()
        .map(NavDestination::viewClass)
        .collect(Collectors.toSet());

    assertEquals(17, routes.size(), "15 registry destinations + login + setup (TECH §7.2)");
    Set<Class<?>> outside = new HashSet<>(routes);
    outside.removeAll(registered);
    assertEquals(Set.of(LoginView.class, SetupView.class), outside);
  }

  @Test
  void views_doNotBranchOnEngineEnum() throws IOException {
    try (Stream<Path> stream = Files.walk(APP_MAIN_SOURCES)) {
      List<Path> viewSources = stream
          .filter(path -> path.toString().endsWith(".java"))
          .filter(path -> APP_MAIN_SOURCES.relativize(path).startsWith("view"))
          .toList();
      for (Path view : viewSources) {
        String source = Files.readString(view);
        assertFalse(
            ENGINE_ENUM_BRANCHING.matcher(source).find(),
            "View contains direct EngineType branching: " + view
        );
        assertFalse(
            ENGINE_SWITCH.matcher(source).find(),
            "View contains engine switch branching: " + view
        );
      }
    }
  }

  /** Compiled app classes, loaded without initialization. */
  private static List<Class<?>> appClasses() throws IOException {
    Path classes = Path.of("target/classes");
    ClassLoader loader = AppArchitectureGuardrailTest.class.getClassLoader();
    try (Stream<Path> stream = Files.walk(classes.resolve("io/github/liquibaseui/app"))) {
      return stream
          .filter(path -> path.toString().endsWith(".class"))
          .map(path -> classes.relativize(path).toString())
          .map(name -> name.substring(0, name.length() - ".class".length()).replace('/', '.').replace('\\', '.'))
          .<Class<?>>map(name -> {
            try {
              return Class.forName(name, false, loader);
            } catch (ClassNotFoundException exception) {
              throw new IllegalStateException(exception);
            }
          })
          .toList();
    }
  }

  private static Properties messages() throws IOException {
    Properties properties = new Properties();
    try (var reader = Files.newBufferedReader(Path.of("src/main/resources/i18n/messages_en.properties"))) {
      properties.load(reader);
    }
    return properties;
  }

  private static boolean sourceContains(Path path, String text) {
    try {
      return Files.readString(path).contains(text);
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to read source: " + path, exception);
    }
  }
}
