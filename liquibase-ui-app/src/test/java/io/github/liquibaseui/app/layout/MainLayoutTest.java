package io.github.liquibaseui.app.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarTester;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.BrandLogo;
import io.github.liquibaseui.app.view.drivers.DriversView;
import io.github.liquibaseui.app.view.firstlaunch.FirstLaunchView;
import io.github.liquibaseui.app.view.locks.LocksView;
import io.github.liquibaseui.app.view.overview.OverviewView;
import io.github.liquibaseui.app.view.schematools.SchemaToolsView;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.SecretStore;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** AC8 and the role filter of AC6: the single shell, its sidebar groups, header and footer. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(MainLayoutTest.InlineBackgroundTasks.class)
class MainLayoutTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-main-layout");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoSpyBean
  private AuthenticationContext authenticationContext;

  @Autowired
  private ApplicationContext context;

  @Autowired
  private SecretStore secretStore;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  /**
   * Runs background work inline, so results reach the UI within the test call. Imported
   * explicitly: with {@code classes} set, a nested test configuration is not picked up.
   */
  @TestConfiguration
  static class InlineBackgroundTasks {
    @Bean
    @Primary
    BackgroundTasks inlineBackgroundTasks() {
      Executor inline = Runnable::run;
      return new BackgroundTasks(inline);
    }
  }

  @BeforeEach
  void openProjectWithCleanTree() {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    projectSession().open(project(), DIRECTORIES.workspaceRoot().resolve("orders-service"));
  }

  @AfterEach
  void lockVault() {
    secretStore.lock();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operator_seesFourGroupsInRegistryOrderWithoutAdminDestinations() {
    navigate(OverviewView.class);

    assertThat($(SideNav.class).all()).extracting(SideNav::getLabel)
        .containsExactly("Workspace", "Operations", "Environment", "Setup");
    assertThat(itemLabels("nav-group-workspace")).containsExactly("Overview", "Changelogs", "Changeset authoring");
    assertThat(itemLabels("nav-group-operations")).containsExactly("Promote DDL", "Data fixes", "Rollback", "Preview & Execute");
    assertThat(itemLabels("nav-group-environment")).containsExactly("Connections", "Locks", "Drift detection");
    assertThat(itemLabels("nav-group-setup")).containsExactly("Audit log", "First launch", "Settings");
    assertThat($(SideNavItem.class).withId("nav-item-drivers").exists()).isFalse();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void drawerBrand_showsLightAndDarkLogoWithVersion() {
    navigate(OverviewView.class);

    Div brand = $(Div.class).id("brand");
    assertThat($(Image.class, brand).all())
        .extracting(Image::getSrc, image -> image.getAlt().orElse(""))
        .containsExactly(
            tuple(BrandLogo.LOGO, "liquibase-ui"),
            tuple(BrandLogo.LOGO_DARK, "liquibase-ui"));
    assertThat($(Span.class, brand).all()).extracting(Span::getText).contains("0.1.0", "Unofficial community UI");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void admin_alsoSeesDrivers() {
    navigate(OverviewView.class);

    assertThat(itemLabels("nav-group-setup")).containsExactly("Drivers", "Audit log", "First launch", "Settings");
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operator_isDeniedTheAdminOnlyDriversRoute() {
    navigate(OverviewView.class);

    try {
      navigate(DriversView.class);
    } catch (RuntimeException expected) {
      // Vaadin's access control rejects the navigation; either outcome keeps the view closed.
    }

    assertThat(getCurrentView()).isNotInstanceOf(DriversView.class);
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void header_showsTitleAndSubtitleOfTheCurrentDestination() {
    navigate(OverviewView.class);
    assertThat($(H1.class).id("page-title").getText()).isEqualTo("Overview");

    LocksView locks = navigate(LocksView.class);

    assertThat($(H1.class).id("page-title").getText()).isEqualTo("Locks");
    assertThat($(Span.class).id("page-subtitle").getText()).isEqualTo("Inspect and release Liquibase locks");
    assertThat(locks.getPageTitle()).isEqualTo("Locks · liquibase-ui");
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void schemaTools_isReachableFromTheHeaderNotTheSidebar() {
    navigate(OverviewView.class);
    assertThat($(SideNavItem.class).withId("nav-item-schema-tools").exists()).isFalse();

    test($(Button.class).id("header-schema-tools")).click();

    assertThat(getCurrentView()).isInstanceOf(SchemaToolsView.class);
    assertThat($(H1.class).id("page-title").getText()).isEqualTo("Schema tools");
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void withoutProject_cardSaysSoAndLogicalDatabaseSelectorIsHidden() {
    projectSession().close();
    navigate(FirstLaunchView.class);

    assertThat($(Span.class).id("project-card-name").getText()).isEqualTo("No project open");
    assertThat($(ComboBox.class).withId("logical-database").exists()).as("hidden").isFalse();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void withProject_cardShowsGitBadgesAndSelectorListsLogicalDatabases() {
    Path root = DIRECTORIES.workspaceRoot().resolve("orders-service");
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 2, true));

    navigate(OverviewView.class);

    assertThat($(Span.class).id("project-card-name").getText()).isEqualTo("orders-service");
    assertThat($(Span.class).id("project-card-path").getText()).isEqualTo("orders-service");
    assertThat($(Span.class).id("project-card-branch").getText()).isEqualTo("main");
    assertThat($(Span.class).id("project-card-uncommitted").getText()).isEqualTo("2 uncommitted");
    verify(gitStatusPort).status(root, List.of(root));

    @SuppressWarnings("unchecked")
    ComboBox<LogicalDatabase> selector = $(ComboBox.class).id("logical-database");
    assertThat(selector.getValue().name()).isEqualTo("orders");
    test(selector).selectItem("billing");

    assertThat(projectSession().selectedLogicalDatabase().orElseThrow().name()).isEqualTo("billing");
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void gitFailure_showsLocalizedNotificationNotRawText() {
    when(gitStatusPort.status(any(), any()))
        .thenThrow(new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "raw jgit detail /srv/secret"));

    navigate(OverviewView.class);

    assertThat(test($(Notification.class).first()).getText())
        .isEqualTo("Something went wrong. See the server log for details.");
    assertThat($(Span.class).withId("project-card-branch").exists()).as("no badge after a failure").isFalse();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void vaultFooter_whenLocked_showsStateButNoUnlockActionToOperator() {
    navigate(OverviewView.class);

    assertThat($(Span.class).id("vault-status").getText()).isEqualTo("Vault locked");
    assertThat($(RouterLink.class).withId("vault-unlock-link").exists()).isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void vaultFooter_offersUnlockToAdminOnlyWhileLocked() {
    navigate(OverviewView.class);
    assertThat($(RouterLink.class).id("vault-unlock-link").getHref()).isEqualTo("settings");

    secretStore.unlock("correct horse battery".toCharArray(), Duration.ofMinutes(5));
    navigate(LocksView.class);

    assertThat($(Span.class).id("vault-status").getText()).isEqualTo("Vault unlocked");
    assertThat($(RouterLink.class).withId("vault-unlock-link").exists()).isFalse();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void userMenu_showsUsernameRoleAndSignsOut() {
    doNothing().when(authenticationContext).logout();
    navigate(OverviewView.class);
    MenuBarTester<MenuBar> menu = new MenuBarTester<>($(MenuBar.class).id("user-menu"));

    assertThat(menu.getItemTexts()).containsExactly("olivia");
    assertThat(menu.getItemTexts("olivia")).containsExactly("Role: Operator", "Sign out");
    menu.clickItem("olivia", "Sign out");

    verify(authenticationContext).logout();
  }

  private List<String> itemLabels(String groupId) {
    return $(SideNav.class).id(groupId).getItems().stream().map(SideNavItem::getLabel).toList();
  }

  private ProjectSession projectSession() {
    return context.getBean(ProjectSession.class);
  }

  private static Project project() {
    return new Project(
        ProjectId.random(),
        "orders-service",
        1,
        Path.of("orders-service"),
        List.of(new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false)),
        List.of(
            new LogicalDatabase(LogicalDatabaseId.random(), "orders", new ChangelogRoots(Path.of("db/orders.yaml"), null)),
            new LogicalDatabase(LogicalDatabaseId.random(), "billing", new ChangelogRoots(Path.of("db/billing.yaml"), null))),
        List.of()
    );
  }
}
