package io.github.liquibaseui.app.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.spring.scopes.VaadinSessionScope;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.navigation.NavDestination;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.view.drivers.DriversView;
import io.github.liquibaseui.app.view.firstlaunch.FirstLaunchView;
import io.github.liquibaseui.app.view.login.LoginView;
import io.github.liquibaseui.app.view.overview.OverviewView;
import io.github.liquibaseui.app.view.settings.SettingsView;
import io.github.liquibaseui.app.view.setup.SetupView;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** AC9 (routing part) and AC10 (scope): project-scoped routes need an open project. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@WithMockUser(username = "ada", roles = "ADMIN")
class ProjectRequiredGuardTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-project-guard");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @Autowired
  private ConfigurableApplicationContext context;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @BeforeEach
  void cleanGitTree() {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
  }

  @Test
  void withoutProject_everyProjectScopedDestinationForwardsToFirstLaunch() {
    List<NavDestination> scoped = NavigationRegistry.destinations().stream()
        .filter(NavDestination::projectScoped)
        .toList();
    assertThat(scoped).isNotEmpty();

    for (NavDestination destination : scoped) {
      navigate(SettingsView.class);
      UI.getCurrent().navigate(destination.viewClass());

      assertThat(getCurrentView()).as(destination.id()).isInstanceOf(FirstLaunchView.class);
      assertThat(UI.getCurrent().getInternals().getActiveViewLocation().getPath()).as(destination.id()).isEmpty();
    }
  }

  @Test
  void withoutProject_nonProjectDestinationsOpen() {
    assertThat(navigate(SettingsView.class)).isNotNull();
    assertThat(navigate(DriversView.class)).isNotNull();
    assertThat(navigate(FirstLaunchView.class)).isNotNull();
  }

  @Test
  void withProject_projectScopedDestinationOpens_andClosingForwardsAgain() {
    projectSession().open(project(), DIRECTORIES.workspaceRoot().resolve("orders-service"));

    assertThat(navigate(OverviewView.class)).isNotNull();

    projectSession().close();
    UI.getCurrent().navigate(OverviewView.class);

    assertThat(getCurrentView()).isInstanceOf(FirstLaunchView.class);
  }

  @Test
  void openProject_isRegisteredForTheEngineRuntimeUnderItsRealRoot() {
    Path root = DIRECTORIES.workspaceRoot().resolve("orders-service");

    projectSession().open(project(), root);

    assertThat(context.getBean(OpenProjectRegistry.class).isOpen(root)).isTrue();
    projectSession().close();
    assertThat(context.getBean(OpenProjectRegistry.class).isOpen(root)).isFalse();
  }

  @Test
  void projectSession_isOneBeanPerVaadinSession() {
    String scope = context.getBeanFactory().getBeanDefinition("projectSession").getScope();

    assertThat(scope).isEqualTo(VaadinSessionScope.VAADIN_SESSION_SCOPE_NAME);
    assertThat(projectSession()).isSameAs(projectSession());
  }

  @Test
  void requiresProject_onlyForProjectScopedRegistryDestinations() {
    assertThat(ProjectRequiredGuard.requiresProject(OverviewView.class)).isTrue();
    assertThat(ProjectRequiredGuard.requiresProject(SettingsView.class)).isFalse();
    assertThat(ProjectRequiredGuard.requiresProject(FirstLaunchView.class)).isFalse();
    assertThat(ProjectRequiredGuard.requiresProject(LoginView.class)).isFalse();
    assertThat(ProjectRequiredGuard.requiresProject(SetupView.class)).isFalse();
    assertThat(ProjectRequiredGuard.requiresProject(null)).isFalse();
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
        List.of(new LogicalDatabase(
            LogicalDatabaseId.random(), "orders", new ChangelogRoots(Path.of("db/orders.yaml"), null))),
        List.of()
    );
  }
}
