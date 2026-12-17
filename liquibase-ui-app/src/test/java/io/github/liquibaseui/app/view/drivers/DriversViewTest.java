package io.github.liquibaseui.app.view.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.CodeBlock;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.app.view.firstlaunch.FirstLaunchView;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** FR-V7-08 / AC6: ADMIN-only driver inventory over a temp data directory; async rescan. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(DriversViewTest.InlineBackgroundTasks.class)
class DriversViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-drivers");

  @Autowired
  private ApplicationContext context;

  @MockitoBean
  private GitStatusPort gitStatusPort;

  private Path drivers;
  private Path extensions;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  /** Runs background work inline, so results reach the UI within the test call. */
  @TestConfiguration
  static class InlineBackgroundTasks {
    @Bean
    @Primary
    BackgroundTasks inlineBackgroundTasks() {
      return new BackgroundTasks((Executor) Runnable::run);
    }
  }

  @BeforeEach
  void freshDirectories() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    drivers = DIRECTORIES.dataDir().resolve("drivers");
    extensions = DIRECTORIES.dataDir().resolve("extensions");
    delete(drivers);
    delete(extensions);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void admin_seesScannedDriversAndExtensions() {
    TestJars.driver(drivers, "postgresql-42.7.3.jar", "org.postgresql.Driver", "42.7.3");
    TestJars.plain(drivers, "notes-backup.jar");
    TestJars.extension(extensions, "liquibase-mongodb.jar", null);

    navigate(DriversView.class);
    GridTester<Grid<DriverRow>, DriverRow> grid = grid();

    assertThat(grid.size()).isEqualTo(3);
    int artifact = grid.getColumnPosition("artifact");
    int detectedClass = grid.getColumnPosition("detectedClass");
    int warning = grid.getColumnPosition("warning");
    assertThat(grid.getCellText(0, artifact)).isEqualTo("notes-backup.jar");
    assertThat(grid.getCellText(0, detectedClass)).isEqualTo("—");
    assertThat(grid.getCellText(0, warning)).isEqualTo("Not a JDBC driver: no META-INF/services/java.sql.Driver entry.");
    assertThat(statusBadge(grid, 0).getText()).isEqualTo("Not loaded");
    assertThat(statusBadge(grid, 0).getThemeNames()).contains(BadgeVariant.ERROR.getVariantName());

    assertThat(grid.getCellText(1, artifact)).isEqualTo("postgresql-42.7.3.jar");
    assertThat(grid.getCellText(1, grid.getColumnPosition("kind"))).isEqualTo("Driver");
    assertThat(grid.getCellText(1, grid.getColumnPosition("version"))).isEqualTo("42.7.3");
    assertThat(grid.getCellText(1, detectedClass)).isEqualTo("org.postgresql.Driver");
    assertThat(grid.getCellText(1, grid.getColumnPosition("coordinates"))).isEqualTo("local:file:postgresql-42.7.3.jar");
    assertThat(grid.getCellText(1, grid.getColumnPosition("sha256"))).matches("[0-9a-f]{16}…");
    assertThat(grid.getCellText(1, warning)).isEmpty();
    assertThat(statusBadge(grid, 1).getText()).isEqualTo("Loaded");

    assertThat(grid.getCellText(2, grid.getColumnPosition("kind"))).isEqualTo("Extension");
    assertThat(statusBadge(grid, 2).getText()).isEqualTo("Loaded with warning");
    assertThat(noDriversNoticeShown()).as("a usable driver exists").isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void rescan_picksUpJarsTheOperatorAddedMeanwhile() {
    navigate(DriversView.class);
    assertThat(grid().size()).isZero();
    assertThat(noDriversNoticeShown()).isTrue();

    TestJars.driver(drivers, "mariadb-java-client-3.4.0.jar", "org.mariadb.jdbc.Driver", "3.4.0");
    Button rescan = $(Button.class).id("rescan-directories");
    test(rescan).click();

    assertThat(grid().size()).isEqualTo(1);
    assertThat(grid().getRow(0).detectedClass()).contains("org.mariadb.jdbc.Driver");
    assertThat(noDriversNoticeShown()).isFalse();
    assertThat(rescan.isEnabled()).as("re-enabled after the scan").isTrue();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void onlyInvalidDrivers_stillShowTheNoDriversNotice() {
    TestJars.plain(drivers, "notes-backup.jar");

    navigate(DriversView.class);

    assertThat(noDriversNoticeShown()).isTrue();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void sandboxWarningAndDirectoriesAreShown_andEveryStringIsTranslated() {
    DriversView view = navigate(DriversView.class);

    Banner warning = $(Banner.class).id("sandbox-warning");
    assertThat(warning.kind()).isEqualTo(Banner.Kind.WARNING);
    assertThat(warning.getElement().getTextRecursively())
        .contains("Class loader isolation is not a sandbox")
        .contains("operating-system permissions");
    assertThat($(Span.class).id("driver-directories").getText())
        .isEqualTo(drivers + " · " + extensions);
    assertThat(view.getElement().getTextRecursively()).doesNotContain("!drivers").doesNotContain("!error");
    assertThat(grid().getHeaderCell(grid().getColumnPosition("detectedClass"))).isEqualTo("Detected class");
    assertThat(view.getPageTitle()).isEqualTo("Drivers · liquibase-ui");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void projectConnectionWithoutLoadedDriver_showsDriverMissingBannerWithCopyableCoordinates() {
    TestJars.driver(drivers, "postgresql-42.7.3.jar", "org.postgresql.Driver", "42.7.3");
    openProjectNeeding("org.mariadb.jdbc:mariadb-java-client:3.4.0");

    navigate(DriversView.class);

    Banner banner = $(Banner.class).id("driver-missing-banner");
    assertThat(banner.kind()).isEqualTo(Banner.Kind.WARNING);
    assertThat(banner.getElement().getTextRecursively()).contains("No matching JDBC driver is installed.");
    assertThat($(CodeBlock.class).all()).extracting(CodeBlock::code)
        .containsExactly("org.mariadb.jdbc:mariadb-java-client:3.4.0");
    assertThat($(Button.class).all()).extracting(Button::getText).contains("Copy");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void noProject_showsNoDriverMissingBanner() {
    navigate(DriversView.class);

    assertThat($(Banner.class).withId("driver-missing-banner").exists()).isFalse();
  }

  private void openProjectNeeding(String coordinates) {
    Environment environment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders",
        new ChangelogRoots(Path.of("ddl/changelog.yaml"), null));
    DatabaseConnection connection = new DatabaseConnection(ConnectionId.random(), "orders@dev", environment.id(),
        orders.id(), EngineType.MARIADB, new ConnectionEndpoint("dev-db", 3306, "orders", null), "orders_app",
        CredentialId.random(), new ArtifactId("missing-sha", coordinates));
    Path root = DIRECTORIES.dataDir();
    Project project = new Project(ProjectId.random(), "orders-service", 1, root, List.of(environment),
        List.of(orders), List.of(connection));
    context.getBean(ProjectSession.class).open(project, root);
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operator_isDenied() {
    navigate(FirstLaunchView.class);

    try {
      navigate(DriversView.class);
    } catch (RuntimeException expected) {
      // Vaadin's access control rejects the navigation; either outcome keeps the view closed.
    }

    assertThat(getCurrentView()).isNotInstanceOf(DriversView.class);
    assertThat($(Grid.class).exists()).isFalse();
  }

  /** Browserless queries match visible components only, so a hidden notice does not exist. */
  private boolean noDriversNoticeShown() {
    return $(Banner.class).withId("no-drivers-notice").exists();
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<DriverRow>, DriverRow> grid() {
    return test((Grid<DriverRow>) $(Grid.class).id("driver-inventory-grid"));
  }

  private static Badge statusBadge(GridTester<Grid<DriverRow>, DriverRow> grid, int row) {
    return (StatusChip) grid.getCellComponent(row, "status");
  }

  private static void delete(Path directory) throws IOException {
    if (!Files.exists(directory)) {
      return;
    }
    try (Stream<Path> entries = Files.walk(directory)) {
      entries.sorted(Comparator.reverseOrder()).forEach(path -> {
        try {
          Files.delete(path);
        } catch (IOException exception) {
          throw new UncheckedIOException(exception);
        }
      });
    }
  }
}
