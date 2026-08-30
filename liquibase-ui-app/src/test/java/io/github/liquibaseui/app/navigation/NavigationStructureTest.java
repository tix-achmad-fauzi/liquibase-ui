package io.github.liquibaseui.app.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.navigation.NavigationStructure.Destination;
import java.util.List;
import org.junit.jupiter.api.Test;

class NavigationStructureTest {

  @Test
  void sections_whenQueried_matchMockupGroupingAndOrder() {
    List<NavigationStructure.Section> sections = NavigationStructure.sections();

    assertEquals(4, sections.size());
    assertEquals("Workspace", sections.get(0).label());
    assertEquals(List.of(Destination.OVERVIEW, Destination.CHANGELOGS), sections.get(0).destinations());
    assertEquals("Operations", sections.get(1).label());
    assertEquals(List.of(Destination.PROMOTE_DDL, Destination.DATA_FIXES, Destination.ROLLBACK), sections.get(1).destinations());
    assertEquals("Environment", sections.get(2).label());
    assertEquals(List.of(Destination.CONNECTIONS, Destination.LOCKS), sections.get(2).destinations());
    assertEquals("Setup", sections.get(3).label());
    assertEquals(List.of(Destination.DRIVERS, Destination.AUDIT_LOG, Destination.FIRST_LAUNCH), sections.get(3).destinations());
  }

  @Test
  void destinationCount_matchesExpectedSidebarItems() {
    long destinationCount = NavigationStructure.sections().stream()
        .mapToLong(section -> section.destinations().size())
        .sum();

    assertEquals(10, destinationCount);
    assertTrue(NavigationStructure.sections().stream()
        .flatMap(section -> section.destinations().stream())
        .allMatch(destination -> destination.subtitle() != null && !destination.subtitle().isBlank()));
    assertTrue(NavigationStructure.sections().stream()
        .flatMap(section -> section.destinations().stream())
        .filter(destination -> destination == Destination.FIRST_LAUNCH)
        .allMatch(destination -> destination.subtitle().contains("no drivers, no project")));
  }
}
