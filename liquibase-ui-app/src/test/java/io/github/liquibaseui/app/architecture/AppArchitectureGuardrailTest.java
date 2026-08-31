package io.github.liquibaseui.app.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.navigation.NavigationStructure;
import io.github.liquibaseui.app.navigation.NavigationStructure.Destination;
import io.github.liquibaseui.app.navigation.NavigationStructure.NavDestination;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class AppArchitectureGuardrailTest {

  private static final Pattern ENGINE_ENUM_BRANCHING = Pattern.compile("==\\s*EngineType\\.|!=\\s*EngineType\\.");
  private static final Pattern ENGINE_SWITCH = Pattern.compile("switch\\s*\\([^\\)]*engine[^\\)]*\\)", Pattern.CASE_INSENSITIVE);

  @Test
  void navigationShell_isSingleBorderPaneRoot() throws IOException {
    try (Stream<Path> stream = Files.walk(Path.of("src/main/java/io/github/liquibaseui/app"))) {
      List<Path> shellCandidates = stream
          .filter(path -> path.toString().endsWith(".java"))
          .filter(path -> sourceContains(path, "extends BorderPane"))
          .toList();

      assertEquals(1, shellCandidates.size());
      assertTrue(shellCandidates.getFirst().toString().endsWith("NavigationShell.java"));
    }
  }

  @Test
  void navigationRegistry_containsCompleteMetadataForAllDestinations() {
    List<NavDestination> destinations = NavigationStructure.destinations();
    assertEquals(Destination.values().length, destinations.size());

    Set<Destination> uniqueDestinations = destinations.stream()
        .map(NavDestination::destination)
        .collect(Collectors.toSet());
    Set<String> stableIds = destinations.stream()
        .map(NavDestination::stableId)
        .collect(Collectors.toSet());

    assertEquals(Destination.values().length, uniqueDestinations.size());
    assertEquals(destinations.size(), stableIds.size());
    assertTrue(destinations.stream().allMatch(value -> value.group() != null));
    assertTrue(destinations.stream().allMatch(value -> !value.labelKey().isBlank()));
  }

  @Test
  void controllers_doNotBranchOnEngineEnum() throws IOException {
    try (Stream<Path> stream = Files.walk(Path.of("src/main/java/io/github/liquibaseui/app/view"))) {
      List<Path> controllers = stream
          .filter(path -> path.toString().endsWith("Controller.java"))
          .toList();
      for (Path controller : controllers) {
        String source = Files.readString(controller);
        assertFalse(
            ENGINE_ENUM_BRANCHING.matcher(source).find(),
            "Controller contains direct EngineType branching: " + controller
        );
        assertFalse(
            ENGINE_SWITCH.matcher(source).find(),
            "Controller contains engine switch branching: " + controller
        );
      }
    }
  }

  private static boolean sourceContains(Path path, String text) {
    try {
      return Files.readString(path).contains(text);
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to read source: " + path, exception);
    }
  }
}
