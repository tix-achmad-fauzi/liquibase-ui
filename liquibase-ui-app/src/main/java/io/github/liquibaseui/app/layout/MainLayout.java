package io.github.liquibaseui.app.layout;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.config.LiquibaseUiProperties;
import io.github.liquibaseui.app.navigation.NavDestination;
import io.github.liquibaseui.app.navigation.NavGroup;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.presentation.GitBadgeView;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.BrandLogo;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.SecretStore;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The single {@link AppLayout} (docs/v7/TECH.md §7.3; guardrail: exactly one subclass).
 *
 * <ul>
 *   <li>Drawer: brand, {@link SidebarProjectCard} (git badges loaded through
 *       {@link BackgroundTasks}), one {@link SideNav} per {@link NavGroup} filtered by role (empty
 *       groups hidden), {@link VaultStatusFooter}.</li>
 *   <li>Navbar: {@link DrawerToggle}, {@link PageHeader}, logical-database {@link ComboBox} from
 *       the open project, header destinations (Schema tools), {@link UserMenu}.</li>
 * </ul>
 *
 * <p>Each navigation refreshes the header, the project card and the vault status. The role filter
 * only hides links: each view's own {@code @RolesAllowed}/{@code @PermitAll} enforces access.
 */
@PermitAll
public class MainLayout extends AppLayout implements AfterNavigationObserver {

  private final ProjectSession projectSession;
  private final SecretStore secretStore;
  private final GitStatusPort gitStatusPort;
  private final BackgroundTasks backgroundTasks;
  private final Path workspaceRoot;
  private final Set<Role> roles;

  private final PageHeader pageHeader = new PageHeader();
  private final SidebarProjectCard projectCard = new SidebarProjectCard();
  private final VaultStatusFooter vaultFooter = new VaultStatusFooter();
  private final ComboBox<LogicalDatabase> logicalDatabase = new ComboBox<>();
  private final Div logicalDatabaseGroup = new Div();

  public MainLayout(
      AuthenticationContext authenticationContext,
      ProjectSession projectSession,
      SecretStore secretStore,
      GitStatusPort gitStatusPort,
      BackgroundTasks backgroundTasks,
      LiquibaseUiProperties properties
  ) {
    this.projectSession = projectSession;
    this.secretStore = secretStore;
    this.gitStatusPort = gitStatusPort;
    this.backgroundTasks = backgroundTasks;
    this.workspaceRoot = properties.workspaceRoot();
    this.roles = Arrays.stream(Role.values())
        .filter(role -> authenticationContext.hasRole(role.name()))
        .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));

    setPrimarySection(Section.DRAWER);
    addClassName("lbui-shell");
    Scroller navScroller = new Scroller(sideNavs());
    navScroller.addClassName("lbui-nav-scroller");
    addToDrawer(brand(), projectCard, navScroller, vaultFooter);
    Div actions = new Div(logicalDatabaseSelector());
    actions.addClassName("lbui-navbar-actions");
    for (NavDestination destination : NavigationRegistry.header(roles)) {
      actions.add(headerButton(destination));
    }
    String username = authenticationContext.getPrincipalName().orElse("");
    Role role = roles.contains(Role.ADMIN) ? Role.ADMIN : roles.stream().findFirst().orElse(null);
    actions.add(new UserMenu(username, role, authenticationContext::logout));
    addToNavbar(new DrawerToggle(), pageHeader, actions);
  }

  @Override
  public void afterNavigation(AfterNavigationEvent event) {
    Component content = getContent();
    NavigationRegistry.forView(content == null ? Object.class : content.getClass())
        .ifPresentOrElse(pageHeader::show, pageHeader::clear);
    refreshProject();
    vaultFooter.show(secretStore.isUnlocked(), roles.contains(Role.ADMIN));
  }

  private void refreshProject() {
    Project project = projectSession.project().orElse(null);
    Path root = projectSession.root().orElse(null);
    if (project == null || root == null) {
      projectCard.showNoProject();
      logicalDatabase.setItems(List.of());
      showLogicalDatabaseSelector(false);
      return;
    }
    projectCard.showProject(project.name(), displayPath(root));
    logicalDatabase.setItems(project.logicalDatabases());
    logicalDatabase.setValue(projectSession.selectedLogicalDatabase().orElse(null));
    showLogicalDatabaseSelector(!project.logicalDatabases().isEmpty());
    backgroundTasks.run(
        projectCard,
        () -> gitStatusPort.status(root, List.of(root)),
        status -> projectCard.showGitStatus(GitBadgeView.of(status))
    );
  }

  /** The project folder relative to the workspace root; never an absolute server path. */
  private String displayPath(Path root) {
    Path normalizedRoot = root.toAbsolutePath().normalize();
    Path normalizedWorkspace = workspaceRoot.toAbsolutePath().normalize();
    if (!normalizedRoot.startsWith(normalizedWorkspace)) {
      return normalizedRoot.getFileName() == null ? "" : normalizedRoot.getFileName().toString();
    }
    return normalizedWorkspace.relativize(normalizedRoot).toString().replace('\\', '/');
  }

  private Component brand() {
    BrandLogo logo = new BrandLogo();
    logo.addClassName("lbui-brand-logo");
    Span version = new Span(getTranslation("shell.productVersion"));
    version.addClassName("lbui-brand-version");
    Span subtitle = new Span(getTranslation("shell.subtitle"));
    subtitle.addClassName("lbui-brand-subtitle");
    Div title = new Div(logo, version);
    title.addClassName("lbui-brand-title");
    Div brand = new Div(title, subtitle);
    brand.setId("brand");
    brand.addClassName("lbui-brand");
    return brand;
  }

  private Component sideNavs() {
    Div navs = new Div();
    navs.addClassName("lbui-side-navs");
    for (NavGroup group : NavGroup.values()) {
      List<NavDestination> destinations = NavigationRegistry.sidebar(group, roles);
      if (destinations.isEmpty()) {
        continue;
      }
      SideNav nav = new SideNav(getTranslation(group.labelKey()));
      nav.setId("nav-group-" + group.name().toLowerCase(Locale.ROOT));
      for (NavDestination destination : destinations) {
        SideNavItem item = new SideNavItem(getTranslation(destination.labelKey()), destination.viewClass());
        item.setId("nav-item-" + destination.id());
        item.setMatchNested(!isRootRoute(destination));
        nav.addItem(item);
      }
      navs.add(nav);
    }
    return navs;
  }

  /** Inline "Logical database" caption plus a compact selector (design header, right side). */
  private Component logicalDatabaseSelector() {
    logicalDatabase.setId("logical-database");
    logicalDatabase.setAriaLabel(getTranslation("shell.logicalDatabase"));
    logicalDatabase.setItemLabelGenerator(LogicalDatabase::name);
    logicalDatabase.addClassName("lbui-logical-database");
    logicalDatabase.addValueChangeListener(event -> {
      if (event.isFromClient() && event.getValue() != null) {
        projectSession.selectLogicalDatabase(event.getValue().id());
      }
    });
    Span caption = new Span(getTranslation("shell.logicalDatabase"));
    caption.addClassName("lbui-logical-database-caption");
    logicalDatabaseGroup.add(caption, logicalDatabase);
    logicalDatabaseGroup.addClassName("lbui-logical-database-group");
    showLogicalDatabaseSelector(false);
    return logicalDatabaseGroup;
  }

  private void showLogicalDatabaseSelector(boolean visible) {
    logicalDatabase.setVisible(visible);
    logicalDatabaseGroup.setVisible(visible);
  }

  private Button headerButton(NavDestination destination) {
    Button button = new Button(getTranslation(destination.labelKey()),
        event -> getUI().ifPresent(ui -> ui.navigate(destination.viewClass())));
    button.setId("header-" + destination.id());
    button.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    return button;
  }

  private static boolean isRootRoute(NavDestination destination) {
    Route route = destination.viewClass().getAnnotation(Route.class);
    return route != null && route.value().isEmpty();
  }
}
