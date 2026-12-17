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
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.port.ChangelogInspector;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * gated/free and {@code extension} badges, the validation banner, and no action buttons.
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

  @Autowired
  private ApplicationContext context;

  private Path root;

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
  void fixtureProject() throws IOException {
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
    assertThat($(Card.class).id("changelog-ddl").getTitleAsText()).isEqualTo("ddl/");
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
  void screenIsReadOnly_noActionButtons() {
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

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(ChangelogRoots changelogs) {
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", changelogs);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root, List.of(dev), List.of(orders), List.of());
    context.getBean(ProjectSession.class).open(project, root);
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
