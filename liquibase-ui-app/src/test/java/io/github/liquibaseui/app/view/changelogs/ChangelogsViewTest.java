package io.github.liquibaseui.app.view.changelogs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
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
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.service.StatusService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.stream.Stream;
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

/**
 * AC12 with fixture changelogs parsed by the real Liquibase inspector: DDL and DML entries, the
 * gated/free and {@code extension} badges and the validation banner. For v12, the Delete action on
 * the real deletion service, with only the database statuses stubbed.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(ChangelogsViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "ada", roles = "ADMIN")
class ChangelogsViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-changelogs");
  private static final Path DDL = Path.of("ddl/db.changelog-master.yaml");
  private static final Path DML = Path.of("dml/db.changelog-dml.yaml");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoSpyBean
  private ChangelogInspector changelogInspector;

  @MockitoBean
  private StatusService statusService;

  @Autowired
  private ApplicationContext context;

  private static final ArrayDeque<Runnable> HELD = new ArrayDeque<>();
  private static boolean holdAfterFirstTask;
  private static boolean holding;

  private Path root;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  /**
   * Runs background work inline, so results reach the UI within the test call. With
   * {@code holdAfterFirstTask}, everything after the file load waits in {@code HELD}.
   */
  @TestConfiguration
  static class InlineBackgroundTasks {
    @Bean
    @Primary
    BackgroundTasks inlineBackgroundTasks() {
      return new BackgroundTasks((Executor) task -> {
        if (holdAfterFirstTask) {
          holdAfterFirstTask = false;
          holding = true;
          task.run();
        } else if (holding) {
          HELD.add(task);
        } else {
          task.run();
        }
      });
    }
  }

  @BeforeEach
  void fixtureProject() throws IOException {
    HELD.clear();
    holdAfterFirstTask = false;
    holding = false;
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    write("ddl/db.changelog-master.yaml", """
        databaseChangeLog:
          - include:
              file: 001-create-orders.yaml
              relativeToChangelogFile: true
          - include:
              file: 002-orders-customer-idx.yaml
              relativeToChangelogFile: true
        """);
    write("ddl/001-create-orders.yaml", """
        databaseChangeLog:
          - changeSet:
              id: 001-create-orders
              author: a.novak
              changes:
                - createTable:
                    tableName: orders
                    columns:
                      - column: {name: id, type: bigint}
              rollback:
                - dropTable: {tableName: orders}
        """);
    write("ddl/002-orders-customer-idx.yaml", """
        databaseChangeLog:
          - changeSet:
              id: 002-orders-customer-idx
              author: a.novak
              changes:
                - sql: {sql: "create index orders_customer_idx on orders(id)"}
        """);
    write("dml/db.changelog-dml.yaml", """
        databaseChangeLog:
          - changeSet:
              id: 2026-08-12-fix-orphan-items
              author: p.mehta
              changes:
                - sql: {sql: "delete from order_items where order_id is null"}
          - changeSet:
              id: 2026-08-28-refund-carrier-fix
              author: r.silva
              context: production
              changes:
                - sql: {sql: "update orders set carrier = 'x' where id = 1"}
        """);
    open(new ChangelogRoots(DDL, DML));
  }

  @Test
  void bothStreams_listTheirChangesets_withModeAndRollbackOrContexts() {
    navigate(ChangelogsView.class);

    assertThat($(Badge.class).id("changelog-ddl-mode").getText()).isEqualTo("Promotion-gated");
    assertThat($(Badge.class).id("changelog-dml-mode").getText()).isEqualTo("Free-running");
    assertThat($(Span.class).id("changelog-ddl-path").getText()).isEqualTo("ddl/");
    Component title = $(Card.class).id("changelog-ddl").getTitle();
    assertThat(descendants(title)).contains($(Span.class).id("changelog-ddl-path"),
        $(Badge.class).id("changelog-ddl-mode"));
    assertThat(((Grid<?>) $(Grid.class).id("changelog-ddl-grid")).getClassNames()).contains("lbui-table--headless");
    assertThat($(Badge.class).id("changelog-ddl-state").getText()).isEqualTo("Valid");
    assertThat($(Paragraph.class).id("changelog-ddl-validation").getText()).isEqualTo("2 changesets, in execution order");

    List<String> ddlRows = rows("ddl");
    assertThat(ddlRows).hasSize(2);
    assertThat(ddlRows.get(0)).startsWith("001-create-orders").contains("rollback defined")
        .contains("a.novak · ddl/001-create-orders.yaml · ");
    assertThat(ddlRows.get(1)).startsWith("002-orders-customer-idx").contains("no rollback");

    List<String> dmlRows = rows("dml");
    assertThat(dmlRows).hasSize(2);
    assertThat(dmlRows.get(0)).startsWith("2026-08-12-fix-orphan-items").contains("contexts: any")
        .contains("p.mehta · dml/db.changelog-dml.yaml");
    assertThat(dmlRows.get(1)).contains("contexts: production");
  }

  @Test
  void changesetsOutsideTheChangesetsFolder_haveNoActionButtons() {
    ChangelogsView view = navigate(ChangelogsView.class);

    assertThat(descendants(view).filter(Button.class::isInstance)).isEmpty();
    for (String stream : List.of("ddl", "dml")) {
      GridTester<Grid<NormalizedChangeset>, NormalizedChangeset> grid = grid(stream);
      for (int row = 0; row < grid.size(); row++) {
        assertThat(descendants(grid.getCellComponent(row, ChangelogCard.ROW_COLUMN))
            .filter(Button.class::isInstance)).isEmpty();
      }
    }
  }

  @Test
  void extensionChangeType_showsTheExtensionBadge() {
    NormalizedChangeset fromExtension = new NormalizedChangeset(0, new ChangesetKey(DML, "p.mehta", "custom-1"),
        new Checksum("LIQUIBASE", "9:abc"), Set.of(), Set.of(), false, "customUpsert", true);
    doReturn(List.of(fromExtension)).when(changelogInspector).inspect(any(), any(), eq(DML));

    navigate(ChangelogsView.class);

    Component cell = grid("dml").getCellComponent(0, ChangelogCard.ROW_COLUMN);
    List<Badge> badges = descendants(cell).filter(Badge.class::isInstance).map(Badge.class::cast).toList();
    assertThat(badges).extracting(Badge::getText).containsExactly("extension");
    assertThat(badges.getFirst().getElement().getAttribute("title")).contains("customUpsert");
    assertThat(descendants(grid("ddl").getCellComponent(0, ChangelogCard.ROW_COLUMN))
        .filter(Badge.class::isInstance)).isEmpty();
  }

  @Test
  void invalidChangelog_showsTranslatedBanner_withoutParserText_andKeepsTheOtherStream() throws IOException {
    write("dml/db.changelog-dml.yaml", "databaseChangeLog:\n  - changeSet: [not, a, changeset]\n");

    navigate(ChangelogsView.class);

    assertThat($(Badge.class).id("changelog-dml-state").getText()).isEqualTo("Invalid");
    assertThat($(Paragraph.class).id("changelog-dml-validation").getText())
        .isEqualTo("The changelog is missing or invalid.");
    assertThat($(Grid.class).withId("changelog-dml-grid").exists()).isFalse();
    assertThat(rows("ddl")).hasSize(2);
    assertThat($(Notification.class).exists()).isFalse();
  }

  @Test
  void missingDmlStream_saysSo() {
    open(new ChangelogRoots(DDL, null));

    navigate(ChangelogsView.class);

    assertThat($(Badge.class).id("changelog-dml-state").getText()).isEqualTo("Not configured");
    assertThat($(Paragraph.class).id("changelog-dml-validation").getText())
        .startsWith("This logical database has no DML changelog.");
    assertThat(rows("ddl")).hasSize(2);
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operatorSeesTheSameReadOnlyLists() {
    ChangelogsView view = navigate(ChangelogsView.class);

    assertThat(rows("ddl")).hasSize(2);
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!changelogs");
    assertThat(view.getPageTitle()).isEqualTo("Changelogs · liquibase-ui");
  }

  @Test
  void delete_whileStatusesAreLoading_hasNoButtonUntilTheyArrive() throws IOException {
    openWithDeletableChangeset(ChangesetState.PENDING);
    holdAfterFirstTask = true;

    navigate(ChangelogsView.class);

    assertThat(rows("ddl")).hasSize(3);
    assertThat(deleteButtons("ddl")).isEmpty();

    HELD.remove().run();

    assertThat(deleteButtons("ddl")).hasSize(1);
  }

  @Test
  void delete_buttonIsOnlyOnTheEligibleRow_andIneligiblePendingRowsSayWhy() throws IOException {
    openWithDeletableChangeset(ChangesetState.PENDING);

    navigate(ChangelogsView.class);

    assertThat(deleteButtons("ddl")).extracting(button -> button.getId().orElseThrow())
        .containsExactly("changelog-ddl-delete-003-add-note");
    assertThat(deleteButtons("ddl").getFirst().getAriaLabel()).contains("Delete changeset 003-add-note");
    // A tertiary variant would override the error-tinted border, so the button stays a bordered error button.
    assertThat(deleteButtons("ddl").getFirst().getThemeNames()).contains("error").doesNotContain("tertiary");
    assertThat(cell("ddl", 0).getElement().getAttribute("title")).contains("cannot be deleted here");
    assertThat(cell("ddl", 2).getElement().getAttribute("title")).isNull();
  }

  @Test
  void delete_whenDeployedSomewhere_hasNoButton() throws IOException {
    openWithDeletableChangeset(ChangesetState.DEPLOYED);

    navigate(ChangelogsView.class);

    assertThat(deleteButtons("ddl")).isEmpty();
  }

  @Test
  void delete_confirmed_removesTheRowAfterTheReload() throws IOException {
    openWithDeletableChangeset(ChangesetState.PENDING);
    navigate(ChangelogsView.class);

    test(deleteButtons("ddl").getFirst()).click();
    test($(ConfirmDialog.class).id("changelogs-delete-dialog")).confirm();

    assertThat(rows("ddl")).hasSize(2);
    assertThat(root.resolve("ddl/changesets/003-add-note.yaml")).doesNotExist();
    assertThat(test($(Notification.class).last()).getText()).isEqualTo("Deleted changeset 003-add-note.");
  }

  @Test
  void delete_cancelled_changesNothing() throws IOException {
    openWithDeletableChangeset(ChangesetState.PENDING);
    navigate(ChangelogsView.class);
    String master = Files.readString(root.resolve(DDL));

    test(deleteButtons("ddl").getFirst()).click();
    test($(ConfirmDialog.class).id("changelogs-delete-dialog")).cancel();

    assertThat(rows("ddl")).hasSize(3);
    assertThat(root.resolve(DDL)).hasContent(master);
    assertThat(root.resolve("ddl/changesets/003-add-note.yaml")).exists();
  }

  @Test
  void delete_whenAppliedSinceThePageLoaded_showsTheError_andDropsTheButton() throws IOException {
    openWithDeletableChangeset(ChangesetState.PENDING);
    navigate(ChangelogsView.class);
    stubStatus(ChangesetState.DEPLOYED);

    test(deleteButtons("ddl").getFirst()).click();
    test($(ConfirmDialog.class).id("changelogs-delete-dialog")).confirm();

    assertThat(test($(Notification.class).last()).getText()).contains("no longer pending");
    assertThat(deleteButtons("ddl")).isEmpty();
    assertThat(root.resolve("ddl/changesets/003-add-note.yaml")).exists();
  }

  @Test
  void delete_whenAnEnvironmentIsUnreadable_showsTheBannerAndNoButtons() throws IOException {
    openWithDeletableChangeset(ChangesetState.PENDING);
    when(statusService.status(any(), any())).thenThrow(new CoreException(ErrorCode.VAULT_LOCKED, "locked"));

    navigate(ChangelogsView.class);

    Banner banner = $(Banner.class).id("changelog-ddl-delete-unavailable");
    assertThat(banner.getElement().getTextRecursively()).contains("environment dev cannot be read");
    assertThat(deleteButtons("ddl")).isEmpty();
    assertThat(rows("ddl")).hasSize(3);
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void delete_isOfferedToAnOperator() throws IOException {
    openWithDeletableChangeset(ChangesetState.PENDING);

    navigate(ChangelogsView.class);

    assertThat(deleteButtons("ddl")).hasSize(1);
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(ChangelogRoots changelogs) {
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", changelogs);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root, List.of(dev), List.of(orders), List.of());
    context.getBean(ProjectSession.class).open(project, root);
  }

  /** Adds a third DDL changeset in its own file, and one environment reporting {@code state}. */
  private void openWithDeletableChangeset(ChangesetState state) throws IOException {
    write("ddl/changesets/003-add-note.yaml", """
        databaseChangeLog:
          - changeSet:
              id: 003-add-note
              author: a.novak
              changes:
                - sql: {sql: "alter table orders add note varchar(20)"}
        """);
    Files.writeString(root.resolve(DDL), """
          - include:
              file: changesets/003-add-note.yaml
              relativeToChangelogFile: true
        """, StandardOpenOption.APPEND);
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", new ChangelogRoots(DDL, DML));
    DatabaseConnection connection = new DatabaseConnection(ConnectionId.random(), "orders-dev", dev.id(), orders.id(),
        EngineType.POSTGRESQL, new ConnectionEndpoint("localhost", 5432, "orders", null, null), "app",
        CredentialId.random(), new ArtifactId("sha256-postgres", "org.postgresql:postgresql:42.7.3"));
    Project project = new Project(ProjectId.random(), "orders-service", 1, root, List.of(dev), List.of(orders),
        List.of(connection));
    context.getBean(ProjectSession.class).open(project, root);
    stubStatus(state);
  }

  private void stubStatus(ChangesetState state) {
    when(statusService.status(any(), any())).thenReturn(Stream
        .of(new ChangesetKey(Path.of("ddl/001-create-orders.yaml"), "a.novak", "001-create-orders"),
            new ChangesetKey(Path.of("ddl/changesets/003-add-note.yaml"), "a.novak", "003-add-note"))
        .map(key -> new ChangesetStatus(key, null, state))
        .toList());
  }

  private Component cell(String stream, int row) {
    return grid(stream).getCellComponent(row, ChangelogCard.ROW_COLUMN);
  }

  private List<Button> deleteButtons(String stream) {
    return java.util.stream.IntStream.range(0, grid(stream).size())
        .mapToObj(row -> cell(stream, row))
        .flatMap(ChangelogsViewTest::descendants)
        .filter(Button.class::isInstance)
        .map(Button.class::cast)
        .toList();
  }

  private void write(String relative, String content) throws IOException {
    Path file = root.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<NormalizedChangeset>, NormalizedChangeset> grid(String stream) {
    return test((Grid<NormalizedChangeset>) $(Grid.class).id("changelog-" + stream + "-grid"));
  }

  private List<String> rows(String stream) {
    GridTester<Grid<NormalizedChangeset>, NormalizedChangeset> grid = grid(stream);
    return java.util.stream.IntStream.range(0, grid.size())
        .mapToObj(row -> ((Div) grid.getCellComponent(row, ChangelogCard.ROW_COLUMN)).getElement().getTextRecursively())
        .toList();
  }

  private static Stream<Component> descendants(Component component) {
    return Stream.concat(Stream.of(component), component.getChildren().flatMap(ChangelogsViewTest::descendants));
  }
}
