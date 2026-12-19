package io.github.liquibaseui.app.view.overview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.presentation.MatrixRowView;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.app.ui.StatusChip.Kind;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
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
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ChangelogInspector;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;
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

/**
 * FR-V7-09 / AC11 with a fake {@link DatabaseStateReader}: every state renders with its
 * {@link StatusChip} variant, and an unreachable environment shows UNAVAILABLE without failing the
 * page.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(OverviewViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class OverviewViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-overview");
  private static final Path CHANGELOG = Path.of("db/changelog.yaml");
  private static final Instant DEPLOYED_AT = Instant.parse("2026-12-01T09:14:00Z");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private DatabaseStateReader databaseStateReader;

  @MockitoBean
  private ChangelogInspector changelogInspector;

  @Autowired
  private ApplicationContext context;

  private final List<NormalizedChangeset> changesets = List.of(
      changeset(0, "001-create-orders", true),
      changeset(1, "002-orders-customer-idx", true),
      changeset(2, "003-create-order-items", false),
      changeset(3, "004-orders-status", true));
  private final Map<String, ConnectionId> connections = new LinkedHashMap<>();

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
  void projectWithFourEnvironments() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    when(changelogInspector.inspect(any(), any(), eq(CHANGELOG))).thenReturn(changesets);
    Path root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", new ChangelogRoots(CHANGELOG, null));
    List<Environment> environments = new ArrayList<>();
    List<DatabaseConnection> databaseConnections = new ArrayList<>();
    String[] names = {"dev", "test", "staging", "production"};
    for (int index = 0; index < names.length; index++) {
      Environment environment = new Environment(EnvironmentId.random(), names[index], new EnvironmentRank(index + 1),
          names[index].equals("production"));
      environments.add(environment);
      DatabaseConnection connection = new DatabaseConnection(ConnectionId.random(), "orders@" + names[index],
          environment.id(), orders.id(), EngineType.POSTGRESQL, new ConnectionEndpoint(names[index] + "-db", 5432, "orders", null),
          "orders_app", CredentialId.random(), new ArtifactId("sha", "local:file:pg.jar"));
      databaseConnections.add(connection);
      connections.put(names[index], connection.id());
    }
    Project project = new Project(ProjectId.random(), "orders-service", 1, root, environments, List.of(orders),
        databaseConnections);
    context.getBean(ProjectSession.class).open(project, root);

    // dev: 001-003 applied, 004 pending. test: 001-002 applied, 003 failed.
    // staging: 001 applied with a different checksum (drift). production: unreachable.
    reads("dev", List.of(applied(0), applied(1), applied(2), status(3, ChangesetState.PENDING, changesets.get(3).checksum())),
        List.of(history(0), history(1), history(2)));
    reads("test", List.of(applied(0), applied(1), status(2, ChangesetState.FAILED, changesets.get(2).checksum())),
        List.of(history(0), history(1)));
    reads("staging", List.of(status(0, ChangesetState.DEPLOYED, new Checksum("LIQUIBASE", "9:edited"))),
        List.of(history(0)));
    when(databaseStateReader.status(connections.get("production")))
        .thenThrow(new CoreException(ErrorCode.HOST_UNREACHABLE, "prod-db:5432 unreachable"));
  }

  @Test
  void everyState_rendersWithItsStatusChipVariant() {
    navigate(OverviewView.class);
    GridTester<Grid<MatrixRowView>, MatrixRowView> grid = matrix();

    assertThat(grid.size()).isEqualTo(4);
    assertThat(chips(grid, "dev")).containsExactly(Kind.DEPLOYED, Kind.DEPLOYED, Kind.DEPLOYED, Kind.PENDING);
    assertThat(chips(grid, "test")).containsExactly(Kind.DEPLOYED, Kind.DEPLOYED, Kind.FAILED, Kind.BLOCKED_BY_GATE);
    assertThat(chips(grid, "staging"))
        .containsExactly(Kind.CHECKSUM_DRIFT, Kind.BLOCKED_BY_GATE, Kind.BLOCKED_BY_GATE, Kind.BLOCKED_BY_GATE);
    StatusChip failed = chip(grid, 2, "test");
    assertThat(failed.getText()).isEqualTo("Failed");
    assertThat(failed.getThemeNames()).contains("error");
    assertThat(chip(grid, 0, "dev").getThemeNames()).contains("success");
    assertThat(chip(grid, 0, "staging").getThemeNames()).contains("warning");
    assertThat(grid.getCellText(2, grid.getColumnPosition("rollback"))).isEqualTo("none defined");
  }

  @Test
  void unreachableEnvironment_showsUnavailable_withoutFailingThePage() {
    navigate(OverviewView.class);
    GridTester<Grid<MatrixRowView>, MatrixRowView> grid = matrix();

    assertThat(chips(grid, "production")).containsOnly(Kind.UNAVAILABLE);
    assertThat($(Paragraph.class).id("environment-unavailable-production").getText())
        .isEqualTo("The database host cannot be reached.").doesNotContain("prod-db");
    assertThat(deployedText("dev")).isEqualTo("3 of 4 changesets deployed");
    assertThat(deployedText("staging")).as("drift is applied").isEqualTo("1 of 4 changesets deployed");
    assertThat($(Notification.class).exists()).as("no error notification").isFalse();
  }

  @Test
  void cellDetail_showsTheDatabasechangelogRow() {
    OverviewView view = navigate(OverviewView.class);
    MatrixRowView firstRow = matrix().getRow(0);

    view.showDetail(firstRow, "staging");

    assertThat($(Span.class).id("cell-detail-id").getText()).isEqualTo("001-create-orders");
    assertThat($(Span.class).id("cell-detail-environment").getText()).isEqualTo("Environment: staging");
    assertThat($(Paragraph.class).id("cell-detail-origin").getText()).contains("a.novak");
    assertThat($(Div.class).id("cell-detail-row").getElement().getTextRecursively()).contains("DATABASECHANGELOG row");
    assertThat(detailRow("cell-detail-executed")).startsWith("Executed").doesNotContain("—");
    assertThat(detailRow("cell-detail-deployment")).isEqualTo("Deployment dep-001");
    assertThat(detailRow("cell-detail-checksum")).isEqualTo("Checksum in the database 9:edited");
    assertThat(detailRow("cell-detail-checksum-changelog")).isEqualTo("Checksum in the changelog 9:c-001-create-orders");

    test($(com.vaadin.flow.component.button.Button.class).id("cell-detail-close")).click();
    assertThat($(Card.class).withId("cell-detail").exists()).as("closed: no visible detail").isFalse();

    view.showDetail(matrix().getRow(3), "test");
    assertThat($(Paragraph.class).id("cell-detail-row").getText()).isEqualTo("No DATABASECHANGELOG row in this environment.");
    assertThat($(Div.class).withId("cell-detail-executed").exists()).as("no table without a row").isFalse();

    view.showDetail(matrix().getRow(0), "production");
    assertThat($(Paragraph.class).id("cell-detail-row").getText())
        .isEqualTo("This environment could not be read, so its DATABASECHANGELOG row is unknown.");
  }

  private String detailRow(String id) {
    return $(Div.class).id(id).getElement().getChildren()
        .map(child -> child.getText()).collect(Collectors.joining(" "));
  }

  @Test
  void environmentCard_putsTheRankAfterTheName_andTheProtectedPillAloneAtTheRight() {
    navigate(OverviewView.class);

    Card production = $(Card.class).id("environment-card-production");
    assertThat(production.getTitle().getChildren().map(child -> child.getElement().getTextRecursively()))
        .containsExactly("production", "rank 4");
    assertThat(production.getHeaderSuffix()).isInstanceOf(Pill.class);
    assertThat(((Pill) production.getHeaderSuffix()).getText()).isEqualTo("Protected");

    Card dev = $(Card.class).id("environment-card-dev");
    assertThat(dev.getTitle().getChildren().map(child -> child.getElement().getTextRecursively()))
        .containsExactly("dev", "rank 1");
    assertThat(dev.getHeaderSuffix()).as("unprotected: nothing at the right").isNull();
  }

  @Test
  void refresh_readsTheDatabasesAgain() {
    navigate(OverviewView.class);
    reads("test", List.of(applied(0), applied(1), applied(2)), List.of(history(0), history(1), history(2)));

    test($(Button.class).id("overview-refresh")).click();

    assertThat(chips(matrix(), "test")).containsExactly(Kind.DEPLOYED, Kind.DEPLOYED, Kind.DEPLOYED, Kind.BLOCKED_BY_GATE);
  }

  @Test
  void unreadableChangelog_isShownInline_andNoDatabaseIsRead() {
    when(changelogInspector.inspect(any(), any(), eq(CHANGELOG)))
        .thenThrow(new CoreException(ErrorCode.CHANGELOG_INVALID, "raw parser detail /srv/x"));

    navigate(OverviewView.class);

    assertThat($(Paragraph.class).id("overview-changelog-failure").getText())
        .startsWith("The DDL changelog of this logical database cannot be read: The changelog is missing or invalid.")
        .doesNotContain("/srv/x");
    assertThat($(Card.class).withId("overview-matrix").exists()).isFalse();
    assertThat($(Notification.class).exists()).isFalse();
    verifyNoInteractions(databaseStateReader);
  }

  @Test
  void everyStringIsTranslated() {
    OverviewView view = navigate(OverviewView.class);
    view.showDetail(matrix().getRow(0), "dev");

    assertThat(view.getElement().getOuterHTML()).doesNotContain("!overview").doesNotContain("!chip");
    assertThat($(Card.class).id("environment-card-production").getElement().getOuterHTML()).contains("Protected");
    assertThat($(Card.class).id("environment-card-dev").getElement().getOuterHTML()).doesNotContain("Protected");
    assertThat(view.getPageTitle()).isEqualTo("Overview · liquibase-ui");
  }

  /** The card's big count and its "of N changesets deployed" suffix, read as one line. */
  private String deployedText(String environment) {
    return $(Paragraph.class).id("environment-deployed-" + environment).getChildren()
        .map(child -> ((Span) child).getText())
        .collect(Collectors.joining(" "));
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void reads(String environment, List<ChangesetStatus> statuses, List<HistoryEntry> history) {
    when(databaseStateReader.status(connections.get(environment))).thenReturn(statuses);
    when(databaseStateReader.history(eq(connections.get(environment)), anyInt())).thenReturn(history);
  }

  private static NormalizedChangeset changeset(int index, String id, boolean rollback) {
    return new NormalizedChangeset(index, new ChangesetKey(CHANGELOG, "a.novak", id),
        new Checksum("LIQUIBASE", "9:c-" + id), Set.of(), Set.of(), rollback);
  }

  private ChangesetStatus applied(int index) {
    return status(index, ChangesetState.DEPLOYED, changesets.get(index).checksum());
  }

  private ChangesetStatus status(int index, ChangesetState state, Checksum checksum) {
    return new ChangesetStatus(changesets.get(index).key(), checksum, state);
  }

  private HistoryEntry history(int index) {
    NormalizedChangeset changeset = changesets.get(index);
    return new HistoryEntry("dep-00" + (index + 1), DEPLOYED_AT.plusSeconds(index), 10, changeset.key(),
        changeset.checksum());
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<MatrixRowView>, MatrixRowView> matrix() {
    return test((Grid<MatrixRowView>) $(Grid.class).id("matrix-grid"));
  }

  private static StatusChip chip(GridTester<Grid<MatrixRowView>, MatrixRowView> grid, int row, String environment) {
    return (StatusChip) grid.getCellComponent(row, MatrixGrid.ENVIRONMENT_COLUMN_PREFIX + environment);
  }

  private static List<Kind> chips(GridTester<Grid<MatrixRowView>, MatrixRowView> grid, String environment) {
    List<Kind> kinds = new ArrayList<>();
    for (int row = 0; row < grid.size(); row++) {
      kinds.add(chip(grid, row, environment).kind());
    }
    return kinds;
  }
}
