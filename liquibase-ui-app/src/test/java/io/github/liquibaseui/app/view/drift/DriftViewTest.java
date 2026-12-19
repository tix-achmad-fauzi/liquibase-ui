package io.github.liquibaseui.app.view.drift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.view.drift.DriftRows.Row;
import io.github.liquibaseui.app.view.drift.DriftView.Target;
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
import io.github.liquibaseui.core.port.DriftDetectionPort;
import io.github.liquibaseui.core.port.DriftDetectionPort.DriftItem;
import io.github.liquibaseui.core.port.DriftDetectionPort.DriftReport;
import io.github.liquibaseui.core.port.DriftDetectionPort.DriftRequest;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
 * FR-19 / AC20 on Drift detection: a manual check of an environment against a baseline
 * environment (default: its predecessor in rank order) of the selected logical database, through
 * a fake {@link DriftDetectionPort}; the report grid, the empty states, and no scheduler or polling
 * in the view (v5 guardrail).
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(DriftViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class DriftViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-drift");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private DriftDetectionPort driftDetectionPort;

  @Autowired
  private ApplicationContext context;

  private Path root;
  private Environment dev;
  private Environment staging;
  private Environment prod;
  private LogicalDatabase orders;
  private DatabaseConnection devOrders;
  private DatabaseConnection stagingOrders;
  private DatabaseConnection prodOrders;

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
  void projectWithThreeEnvironments() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service-" + System.nanoTime()));
    dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    staging = new Environment(EnvironmentId.random(), "staging", new EnvironmentRank(2), false);
    prod = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(3), true);
    orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", new ChangelogRoots(Path.of("ddl/changelog.yaml"), null));
    devOrders = connection("orders@dev", dev, orders);
    stagingOrders = connection("orders@staging", staging, orders);
    prodOrders = connection("orders@prod", prod, orders);
    open(List.of(prodOrders, devOrders, stagingOrders));
  }

  @Test
  void checkingAnEnvironment_defaultsTheBaselineToItsPredecessor_andShowsTheReport() {
    when(driftDetectionPort.detect(any())).thenReturn(new DriftReport(true, List.of(
        new DriftItem("MISSING_COLUMN", "public.orders.discount", "Missing Column: public.orders.discount"),
        new DriftItem("UNEXPECTED_TABLE", "legacy_orders", "Unexpected Table: legacy_orders"),
        new DriftItem("CHANGED_COLUMN", "public.orders.amount", "type changed from 'numeric(12,2)' to 'numeric(10,2)'")
    ), "Drift detected: 3 difference(s)"));
    navigate(DriftView.class);
    assertThat(targetField("drift-target").getListDataView().getItems().map(this::label))
        .as("rank order").containsExactly("dev (orders@dev)", "staging (orders@staging)", "production (orders@prod)");
    assertThat($(Button.class).id("drift-run").isEnabled()).isFalse();

    test(targetField("drift-target")).selectItem("production (orders@prod)");
    assertThat(label(targetField("drift-baseline").getValue())).isEqualTo("staging (orders@staging)");
    test($(Button.class).id("drift-run")).click();

    ArgumentCaptor<DriftRequest> request = ArgumentCaptor.forClass(DriftRequest.class);
    verify(driftDetectionPort).detect(request.capture());
    assertThat(request.getValue().expectedConnectionId()).isEqualTo(stagingOrders.id());
    assertThat(request.getValue().actualConnectionId()).isEqualTo(prodOrders.id());
    assertThat(request.getValue().defaultSchemaName()).isNull();
    assertThat($(Badge.class).id("drift-outcome").getElement().getAttribute("data-outcome")).isEqualTo("drift");
    assertThat($(Paragraph.class).id("drift-summary").getText())
        .isEqualTo("production differs from its baseline staging in 3 objects.");
    assertThat(column(DriftView.KIND_COLUMN)).containsExactly("Missing", "Unexpected", "Changed");
    assertThat(column(DriftView.TYPE_COLUMN)).containsExactly("Column", "Table", "Column");
    assertThat(column(DriftView.OBJECT_COLUMN)).containsExactly("public.orders.discount", "legacy_orders", "public.orders.amount");
    assertThat(column(DriftView.DETAIL_COLUMN)).containsExactly(
        "In staging, not in production.", "In production, not in staging.", "type changed from 'numeric(12,2)' to 'numeric(10,2)'");
  }

  @Test
  void aChangedBaselineAndSchema_areSent_andNoDriftHidesTheGrid() {
    when(driftDetectionPort.detect(any())).thenReturn(new DriftReport(false, List.of(), "No drift detected"));
    navigate(DriftView.class);
    test(targetField("drift-target")).selectItem("production (orders@prod)");
    test(targetField("drift-baseline")).selectItem("dev (orders@dev)");
    test($(TextField.class).id("drift-schema")).setValue(" sales ");
    test($(Button.class).id("drift-run")).click();

    ArgumentCaptor<DriftRequest> request = ArgumentCaptor.forClass(DriftRequest.class);
    verify(driftDetectionPort).detect(request.capture());
    assertThat(request.getValue().expectedConnectionId()).isEqualTo(devOrders.id());
    assertThat(request.getValue().defaultSchemaName()).isEqualTo("sales");
    assertThat($(Badge.class).id("drift-outcome").getElement().getAttribute("data-outcome")).isEqualTo("none");
    assertThat($(Paragraph.class).id("drift-summary").getText()).isEqualTo("production matches its baseline dev.");
    assertThat($(Grid.class).withId("drift-report").exists()).as("no rows to show").isFalse();

    test($(TextField.class).id("drift-schema")).setValue("public");
    assertThat($(Badge.class).withId("drift-outcome").exists()).as("input changed").isFalse();
  }

  @Test
  void anUnknownItem_keepsItsRawTypeAndDetail() {
    when(driftDetectionPort.detect(any())).thenReturn(new DriftReport(true,
        List.of(new DriftItem("DRIFT", "schema", "Differences detected")), "Drift detected: 1 difference(s)"));
    navigate(DriftView.class);
    test(targetField("drift-target")).selectItem("staging (orders@staging)");
    test($(Button.class).id("drift-run")).click();

    assertThat($(Paragraph.class).id("drift-summary").getText()).isEqualTo("staging differs from its baseline dev in 1 object.");
    assertThat(column(DriftView.KIND_COLUMN)).containsExactly("Other");
    assertThat(column(DriftView.TYPE_COLUMN)).containsExactly("DRIFT");
    assertThat(column(DriftView.DETAIL_COLUMN)).containsExactly("Differences detected");
  }

  @Test
  void theFirstEnvironment_hasNoDefaultBaseline_andTheSameEnvironmentCannotBeCompared() {
    navigate(DriftView.class);
    Button run = $(Button.class).id("drift-run");

    test(targetField("drift-target")).selectItem("dev (orders@dev)");
    assertThat(targetField("drift-baseline").getValue()).isNull();
    assertThat(run.isEnabled()).isFalse();
    test(targetField("drift-baseline")).selectItem("dev (orders@dev)");
    assertThat(run.isEnabled()).as("same environment").isFalse();
    test(targetField("drift-baseline")).selectItem("staging (orders@staging)");
    assertThat(run.isEnabled()).isTrue();
    verify(driftDetectionPort, never()).detect(any());
  }

  @Test
  void fewerThanTwoEnvironmentsForTheSelectedLogicalDatabase_showsTheEmptyState() {
    LogicalDatabase billing = new LogicalDatabase(LogicalDatabaseId.random(), "billing",
        new ChangelogRoots(Path.of("billing/changelog.yaml"), null));
    Project project = new Project(ProjectId.random(), "orders-service", 1, root, List.of(prod, dev, staging),
        List.of(orders, billing), List.of(prodOrders, connection("billing@dev", dev, billing)));
    ProjectSession session = context.getBean(ProjectSession.class);
    session.open(project, root);
    session.selectLogicalDatabase(orders.id());

    navigate(DriftView.class);

    assertThat($(Paragraph.class).id("drift-empty").getText()).startsWith("Drift detection compares two environments");
    assertThat($(Button.class).withId("drift-run").exists()).isFalse();
  }

  @Test
  void noPollingOrScheduler_theCheckRunsOncePerClick() throws IOException, URISyntaxException {
    when(driftDetectionPort.detect(any())).thenReturn(new DriftReport(false, List.of(), "No drift detected"));
    navigate(DriftView.class);
    assertThat(UI.getCurrent().getPollInterval()).isEqualTo(-1);
    verify(driftDetectionPort, never()).detect(any());

    test(targetField("drift-target")).selectItem("production (orders@prod)");
    test($(Button.class).id("drift-run")).click();

    verify(driftDetectionPort, times(1)).detect(any());
    assertThat(UI.getCurrent().getPollInterval()).isEqualTo(-1);
    Path classes = Path.of(DriftView.class.getResource("DriftView.class").toURI()).getParent();
    try (Stream<Path> files = Files.list(classes)) {
      for (Path file : files.filter(value -> value.toString().endsWith(".class")).toList()) {
        assertThat(new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1))
            .as(file.getFileName().toString())
            .doesNotContain("setPollInterval", "java/util/Timer", "ScheduledExecutorService", "ScheduledFuture",
                "org/springframework/scheduling");
      }
    }
  }

  @Test
  void pageTitleAndTranslations_andNoCredentialFields() {
    DriftView view = navigate(DriftView.class);

    assertThat(view.getPageTitle()).isEqualTo("Drift detection · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!drift").doesNotContain("!error");
    assertThat($(PasswordField.class).all()).isEmpty();
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(List<DatabaseConnection> connections) {
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(prod, dev, staging), List.of(orders), connections);
    ProjectSession session = context.getBean(ProjectSession.class);
    session.open(project, root);
    session.selectLogicalDatabase(orders.id());
  }

  @SuppressWarnings("unchecked")
  private ComboBox<Target> targetField(String id) {
    return (ComboBox<Target>) $(ComboBox.class).id(id);
  }

  private String label(Target target) {
    return target.environment().name() + " (" + target.connection().name() + ")";
  }

  @SuppressWarnings("unchecked")
  private List<String> column(String key) {
    GridTester<Grid<Row>, Row> grid = test((Grid<Row>) $(Grid.class).id("drift-report"));
    int index = grid.getComponent().getColumns().indexOf(grid.getComponent().getColumnByKey(key));
    return IntStream.range(0, grid.size()).mapToObj(row -> grid.getCellText(row, index)).toList();
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @Test
  void inputs_sitOnThePage_withFixedWidths_andCheckDriftIsAFilledPrimaryButton() {
    navigate(DriftView.class);

    Button run = $(Button.class).id("drift-run");
    assertThat(run.getThemeNames()).contains("primary");
    assertThat(run.hasClassName("lbui-button--primary-outline")).isFalse();
    assertThat(targetField("drift-target").getWidth()).isEqualTo("240px");
    assertThat(targetField("drift-baseline").getWidth()).isEqualTo("260px");
    assertThat($(TextField.class).id("drift-schema").getWidth()).isEqualTo("220px");
    assertThat(run.findAncestor(com.vaadin.flow.component.card.Card.class)).isNull();
    assertThat($(Paragraph.class).id("drift-intro").findAncestor(com.vaadin.flow.component.card.Card.class)).isNull();
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(DriftView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
