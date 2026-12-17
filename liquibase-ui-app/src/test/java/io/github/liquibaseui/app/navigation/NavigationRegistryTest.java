package io.github.liquibaseui.app.navigation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.app.view.drivers.DriversView;
import io.github.liquibaseui.app.view.schematools.SchemaToolsView;
import io.github.liquibaseui.core.domain.user.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NavigationRegistryTest {

  private static final Set<Role> ADMIN = EnumSet.of(Role.ADMIN);
  private static final Set<Role> OPERATOR = EnumSet.of(Role.OPERATOR);

  @Test
  void destinations_areFifteenInRegistryOrderWithOneHeaderEntry() {
    assertThat(NavigationRegistry.destinations()).extracting(NavDestination::id).containsExactly(
        "overview", "changelogs", "authoring", "schema-tools",
        "promote", "data-fixes", "rollback", "preview",
        "connections", "locks", "drift",
        "drivers", "audit", "first-launch", "settings");
    assertThat(NavigationRegistry.destinations())
        .filteredOn(destination -> destination.placement() == NavPlacement.HEADER)
        .extracting(NavDestination::viewClass)
        .containsExactly(SchemaToolsView.class);
  }

  @Test
  void sidebar_forAdmin_listsEveryGroupInOrder() {
    assertThat(ids(NavGroup.WORKSPACE, ADMIN)).containsExactly("overview", "changelogs", "authoring");
    assertThat(ids(NavGroup.OPERATIONS, ADMIN)).containsExactly("promote", "data-fixes", "rollback", "preview");
    assertThat(ids(NavGroup.ENVIRONMENT, ADMIN)).containsExactly("connections", "locks", "drift");
    assertThat(ids(NavGroup.SETUP, ADMIN)).containsExactly("drivers", "audit", "first-launch", "settings");
  }

  @Test
  void sidebar_forOperator_hidesAdminOnlyDrivers() {
    assertThat(ids(NavGroup.SETUP, OPERATOR)).containsExactly("audit", "first-launch", "settings");
    assertThat(NavigationRegistry.forView(DriversView.class).orElseThrow().requiredRole()).contains(Role.ADMIN);
    assertThat(NavigationRegistry.header(OPERATOR)).hasSize(1);
  }

  @Test
  void sidebar_forNoRole_showsOnlyUnrestrictedDestinations() {
    assertThat(NavigationRegistry.destinations().stream()
        .filter(destination -> destination.visibleTo(Set.of()))
        .map(NavDestination::id))
        .doesNotContain("drivers")
        .hasSize(14);
  }

  @Test
  void lookups_findByViewAndId() {
    assertThat(NavigationRegistry.byId("locks").labelKey()).isEqualTo("nav.locks");
    assertThat(NavigationRegistry.byId("locks").subtitleKey()).isEqualTo("nav.locks.subtitle");
    assertThat(NavigationRegistry.forView(String.class)).isEmpty();
    assertThatThrownBy(() -> NavigationRegistry.byId("nope")).isInstanceOf(IllegalArgumentException.class);
  }

  private static List<String> ids(NavGroup group, Set<Role> roles) {
    return NavigationRegistry.sidebar(group, roles).stream().map(NavDestination::id).toList();
  }
}
