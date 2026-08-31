package io.github.liquibaseui.app.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.navigation.NavigationStructure.Destination;
import io.github.liquibaseui.app.navigation.NavigationStructure.Group;
import java.util.List;
import org.junit.jupiter.api.Test;

class NavigationStructureTest {

  @Test
  void sections_whenQueried_matchMockupGroupingAndOrder() {
    List<NavigationStructure.Section> sections = NavigationStructure.sections();

    assertEquals(4, sections.size());
    assertEquals(Group.WORKSPACE, sections.get(0).group());
    assertEquals(
        List.of(Destination.OVERVIEW, Destination.CHANGELOGS),
        sections.get(0).destinations().stream().map(NavigationStructure.NavDestination::destination).toList()
    );
    assertEquals(Group.OPERATIONS, sections.get(1).group());
    assertEquals(
        List.of(Destination.PROMOTE_DDL, Destination.DATA_FIXES, Destination.ROLLBACK),
        sections.get(1).destinations().stream().map(NavigationStructure.NavDestination::destination).toList()
    );
    assertEquals(Group.ENVIRONMENT, sections.get(2).group());
    assertEquals(
        List.of(Destination.CONNECTIONS, Destination.LOCKS),
        sections.get(2).destinations().stream().map(NavigationStructure.NavDestination::destination).toList()
    );
    assertEquals(Group.SETUP, sections.get(3).group());
    assertEquals(
        List.of(Destination.DRIVERS, Destination.AUDIT_LOG, Destination.FIRST_LAUNCH),
        sections.get(3).destinations().stream().map(NavigationStructure.NavDestination::destination).toList()
    );
  }

  @Test
  void destinationCount_matchesExpectedSidebarItems() {
    List<NavigationStructure.NavDestination> destinations = NavigationStructure.destinations();

    assertEquals(10, destinations.size());
    assertTrue(destinations.stream().allMatch(destination -> !destination.stableId().isBlank()));
    assertTrue(destinations.stream().allMatch(destination -> !destination.labelKey().isBlank()));
    assertTrue(destinations.stream().allMatch(destination -> !destination.fxmlPath().isBlank()));
    assertTrue(destinations.stream().allMatch(destination -> !destination.controllerClass().isBlank()));
    assertTrue(destinations.stream().allMatch(destination -> !destination.mockupRef().isBlank()));
    assertTrue(destinations.stream()
        .filter(destination -> destination.destination() == Destination.FIRST_LAUNCH)
        .allMatch(destination -> destination.subtitle().contains("no drivers, no project")));
  }
}
