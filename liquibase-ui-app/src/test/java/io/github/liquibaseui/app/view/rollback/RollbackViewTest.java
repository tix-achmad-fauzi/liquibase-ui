package io.github.liquibaseui.app.view.rollback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.ComboBoxBase;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.IntegerField;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.CodeBlock;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.app.ui.TypedConfirmationField;
import io.github.liquibaseui.app.view.rollback.RollbackScopeLoader.Row;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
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
import io.github.liquibaseui.core.port.AuditRepository.AuditEvent;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidate;
import io.github.liquibaseui.core.service.RollbackService.RollbackSqlResult;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseRollbackAdapter;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseRollbackSqlAdapter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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
 * AC15 on Rollback: by count, tag or date, the scope rows show what the rollback covers; any scoped
 * row without a defined, supported rollback disables Preview and Execute; otherwise preview →
 * execute rolls back exactly the previewed target, audited as the logged-in user.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(RollbackViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class RollbackViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-rollback");
  private static final Path DDL = Path.of("ddl/changelog.yaml");
  private static final ChangesetKey FIRST = new ChangesetKey(DDL, "a.lee", "001-create-orders");
  private static final ChangesetKey SECOND = new ChangesetKey(DDL, "a.lee", "002-orders-status-check");
  private static final ChangesetKey THIRD = new ChangesetKey(DDL, "a.lee", "003-shipments-fk");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private DatabaseStateReader databaseStateReader;

  @MockitoBean
  private LiquibaseRollbackAdapter rollbackAdapter;

  @MockitoBean
  private LiquibaseRollbackSqlAdapter rollbackSqlAdapter;

  @MockitoBean
  private MigrationEngine migrationEngine;

  @MockitoBean
  private AuditRepository auditRepository;

  @Autowired
  private ApplicationContext context;

  private Path root;
  private DatabaseConnection dev;
  private DatabaseConnection prod;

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
  void devAndProduction() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    when(rollbackAdapter.generate(any(), any())).thenAnswer(invocation -> {
      RollbackTarget target = invocation.getArgument(1);
      return "-- rollback-sql " + target.canonical();
    });
    when(migrationEngine.execute(any(), anyString())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return new ExecutionResult(plan.id(), true, "Liquibase rollback completed", Instant.now());
    });
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    open(true);
    // Three changesets applied on both, oldest first; a pending one is not part of the history.
    for (DatabaseConnection connection : List.of(dev, prod)) {
      when(databaseStateReader.status(connection.id())).thenReturn(List.of(
          applied(FIRST), applied(SECOND), applied(THIRD),
          new ChangesetStatus(new ChangesetKey(DDL, "a.lee", "004-pending"), checksum("004"), ChangesetState.PENDING)));
      when(rollbackAdapter.read(eq(connection.id()), eq(RollbackTarget.byCount(1))))
          .thenReturn(List.of(candidate(THIRD, true, true)));
    }
  }

  @Test
  void byCount_showsTheScopeNewestFirst_andAllowsPreviewButNotExecute() {
    navigate(RollbackView.class);

    assertThat(test(targets()).getSelected()).isEqualTo(dev);
    assertThat(test(method()).getSelected()).isEqualTo(RollbackTarget.Selector.COUNT);
    assertThat(ids()).containsExactly("003-shipments-fk", "002-orders-status-check", "001-create-orders");
    assertThat(states()).containsExactly("in-scope", "untouched", "untouched");
    assertThat($(Card.class).id("rollback-scope").getTitleAsText())
        .isEqualTo("Applied changesets, newest first — 1 of 3 applied changesets in scope");
    assertThat($(Banner.class).withId("rollback-blocked").exists()).as("not blocked").isFalse();
    assertThat($(Paragraph.class).id("rollback-honesty").isVisible()).isTrue();
    assertThat(button("preview-execute").getText()).isEqualTo("Roll back");
    assertThat(button("preview-run").isEnabled()).isTrue();
    assertThat(button("preview-execute").isEnabled()).as("not previewed").isFalse();
  }

  @Test
  void anyUnsupportedRowInScope_disablesPreviewAndExecute_andSaysWhy() {
    when(rollbackAdapter.read(dev.id(), RollbackTarget.byCount(3))).thenReturn(List.of(
        candidate(THIRD, true, true), candidate(SECOND, false, false), candidate(FIRST, true, false)));
    navigate(RollbackView.class);
    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).as("count 1 previewed").isTrue();

    test(count()).setValue(3);

    assertThat(states()).containsExactly("in-scope", "blocked", "blocked");
    assertThat(warnings()).containsExactly(
        "No rollback defined in ddl/changelog.yaml", "Rollback is not supported for this database");
    assertThat($(Banner.class).id("rollback-blocked").isVisible()).isTrue();
    assertThat(button("preview-run").isEnabled()).isFalse();
    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat($(Pre.class).withId("preview-sql").exists()).as("stale preview cleared").isFalse();
    verify(rollbackAdapter, never()).generate(dev.id(), RollbackTarget.byCount(3));
  }

  @Test
  void rollbackSql_showsUnderEverySupportedRow_andNothingUnderBlockedOrUntouchedRows() {
    when(rollbackAdapter.read(dev.id(), RollbackTarget.byCount(3))).thenReturn(List.of(
        candidate(THIRD, true, true), candidate(SECOND, false, false), candidate(FIRST, true, false)));
    when(rollbackSqlAdapter.read(dev.id(), RollbackTarget.byCount(3))).thenReturn(Map.of(
        identifier(THIRD), RollbackSqlResult.ofSql("ALTER TABLE shipments DROP CONSTRAINT fk;")));

    navigate(RollbackView.class);
    test(count()).setValue(3);

    assertThat(sqlBlocks()).containsExactly(List.of("ALTER TABLE shipments DROP CONSTRAINT fk;"), List.of(), List.of());
    assertThat(sqlBlocks().stream().flatMap(List::stream)).hasSize(1);
    assertThat(descendants(cells().getFirst()).filter(Button.class::isInstance).map(Button.class::cast)
        .map(Button::getText)).contains("Copy SQL");
  }

  @Test
  void rollbackSql_showsOnlyUnderTheInScopeRow_whenOtherRowsAreUntouched() {
    when(rollbackSqlAdapter.read(dev.id(), RollbackTarget.byCount(1))).thenReturn(Map.of(
        identifier(THIRD), RollbackSqlResult.ofSql("DELETE FROM t;")));

    navigate(RollbackView.class);

    assertThat(states()).containsExactly("in-scope", "untouched", "untouched");
    assertThat(sqlBlocks()).containsExactly(List.of("DELETE FROM t;"), List.of(), List.of());
  }

  @Test
  void rollbackSql_failureOfOneRow_showsItsTypedErrorOnThatRowOnly() {
    when(rollbackAdapter.read(dev.id(), RollbackTarget.byCount(2))).thenReturn(List.of(
        candidate(THIRD, true, true), candidate(SECOND, true, true)));
    when(rollbackSqlAdapter.read(dev.id(), RollbackTarget.byCount(2))).thenReturn(Map.of(
        identifier(THIRD), RollbackSqlResult.ofSql("DELETE FROM t;"),
        identifier(SECOND), RollbackSqlResult.ofError(ErrorCode.CHANGELOG_INVALID)));

    navigate(RollbackView.class);
    test(count()).setValue(2);

    assertThat(sqlBlocks()).containsExactly(List.of("DELETE FROM t;"), List.of(), List.of());
    assertThat(sqlErrors()).containsExactly(List.of(), List.of("CHANGELOG_INVALID"), List.of());
    assertThat(button("preview-run").isEnabled()).as("screen still works").isTrue();
  }

  @Test
  void preview_thenExecute_rollsBackExactlyThePreviewedTarget_auditedAsTheOperator() {
    navigate(RollbackView.class);

    test(button("preview-run")).click();
    assertThat($(Pre.class).id("preview-sql").getText()).isEqualTo("-- rollback-sql COUNT:1");
    test(button("preview-execute")).click();

    ArgumentCaptor<OperationPlan> executed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).execute(executed.capture(), anyString());
    assertThat(executed.getValue().type()).isEqualTo(OperationType.ROLLBACK_COUNT);
    assertThat(executed.getValue().rollbackTarget()).isEqualTo(RollbackTarget.byCount(1));
    assertThat(executed.getValue().eligibleChangesetCount()).isEqualTo(1);
    assertThat(executed.getValue().connectionId()).isEqualTo(dev.id());
    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, times(2)).append(events.capture());
    assertThat(events.getAllValues()).extracting(AuditEvent::actor).containsOnly("olivia");
    assertThat(test($(Notification.class).last()).getText()).startsWith("Executed. Audit id: ");
  }

  @Test
  void byTagAndByDate_scopeAndPlanTheEnteredTarget() {
    when(rollbackAdapter.read(dev.id(), RollbackTarget.byTag("release-1")))
        .thenReturn(List.of(candidate(THIRD, true, true), candidate(SECOND, true, true)));
    Instant cutoff = Instant.parse("2026-12-01T08:30:00Z");
    when(rollbackAdapter.read(dev.id(), RollbackTarget.byDate(cutoff)))
        .thenReturn(List.of(candidate(THIRD, true, true)));
    navigate(RollbackView.class);

    test(method()).selectItem("By tag");
    assertThat(button("preview-run").isEnabled()).as("no tag entered").isFalse();
    type(" release-1 ");

    assertThat(states()).containsExactly("in-scope", "in-scope", "untouched");
    test(button("preview-run")).click();
    assertThat($(Pre.class).id("preview-sql").getText()).isEqualTo("-- rollback-sql TAG:release-1");

    test(method()).selectItem("By date");
    assertThat($(DateTimePicker.class).id("rollback-date").getHelperText()).isEqualTo("Date and time in UTC");
    test($(DateTimePicker.class).id("rollback-date")).setValue(LocalDateTime.of(2026, 12, 1, 8, 30));

    assertThat(states()).containsExactly("in-scope", "untouched", "untouched");
    test(button("preview-run")).click();
    assertThat($(Pre.class).id("preview-sql").getText()).isEqualTo("-- rollback-sql DATE:2026-12-01T08:30:00Z");
  }

  @Test
  void tagSuggestions_followTheTargetNewestFirst_andKeepTheEnteredTag() {
    tagged(dev, "release-1", "release-2");
    tagged(prod, "prod-1");
    when(rollbackAdapter.read(dev.id(), RollbackTarget.byTag("release-2")))
        .thenReturn(List.of(candidate(THIRD, true, true)));
    navigate(RollbackView.class);
    test(method()).selectItem("By tag");

    assertThat(test(tag()).getSuggestions()).containsExactly("release-2", "release-1");
    test(tag()).selectItem("release-2");
    assertThat(states()).containsExactly("in-scope", "untouched", "untouched");
    test(button("preview-run")).click();
    assertThat($(Pre.class).id("preview-sql").getText()).isEqualTo("-- rollback-sql TAG:release-2");

    test(targets()).selectItem("orders@prod");

    assertThat(test(tag()).getSuggestions()).containsExactly("prod-1");
    assertThat(tag().getValue()).isEqualTo("release-2");
  }

  @Test
  void tagReadFailure_leavesNoSuggestionsAndNoNotification_andATypedTagStillWorks() {
    when(databaseStateReader.history(dev.id(), Integer.MAX_VALUE))
        .thenThrow(new CoreException(ErrorCode.HOST_UNREACHABLE, "down"));
    when(rollbackAdapter.read(dev.id(), RollbackTarget.byTag("release-1")))
        .thenReturn(List.of(candidate(THIRD, true, true)));
    navigate(RollbackView.class);
    test(method()).selectItem("By tag");

    assertThat(test(tag()).getSuggestions()).isEmpty();
    assertThat($(Notification.class).all()).isEmpty();
    type("release-1");

    assertThat(states()).containsExactly("in-scope", "untouched", "untouched");
    assertThat(button("preview-run").isEnabled()).isTrue();
  }

  @Test
  void protectedTarget_requiresTheTypedConnectionName() {
    navigate(RollbackView.class);
    test(targets()).selectItem("orders@prod");

    assertThat($(Pill.class).id("preview-protected").isVisible()).isTrue();
    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).isFalse();

    test($(TypedConfirmationField.class).id("preview-confirmation")).setValue("orders@prod");

    assertThat(button("preview-execute").isEnabled()).isTrue();
    assertThat(context.getBean(ProjectSession.class).selectedConnection()).contains(prod);
  }

  @Test
  void logicalDatabaseWithoutConnections_showsTheEmptyState() {
    open(false);

    navigate(RollbackView.class);

    assertThat($(Paragraph.class).id("rollback-empty").getText())
        .startsWith("The selected logical database has no connections.");
    assertThat($(Button.class).withId("preview-run").exists()).isFalse();
  }

  @Test
  void pageTitleAndTranslations() {
    RollbackView view = navigate(RollbackView.class);

    assertThat(view.getPageTitle()).isEqualTo("Rollback · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!rollback").doesNotContain("!preview");
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(boolean withConnections) {
    Environment devEnvironment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment prodEnvironment = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(2), true);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", new ChangelogRoots(DDL, null));
    dev = connection("orders@dev", devEnvironment, orders);
    prod = connection("orders@prod", prodEnvironment, orders);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(prodEnvironment, devEnvironment), List.of(orders), withConnections ? List.of(prod, dev) : List.of());
    context.getBean(ProjectSession.class).open(project, root);
  }

  @SuppressWarnings("unchecked")
  private RadioButtonGroup<DatabaseConnection> targets() {
    return (RadioButtonGroup<DatabaseConnection>) $(RadioButtonGroup.class).id("rollback-target");
  }

  @SuppressWarnings("unchecked")
  private RadioButtonGroup<RollbackTarget.Selector> method() {
    return (RadioButtonGroup<RollbackTarget.Selector>) $(RadioButtonGroup.class).id("rollback-method");
  }

  @SuppressWarnings("unchecked")
  private ComboBox<String> tag() {
    return (ComboBox<String>) $(ComboBox.class).id("rollback-tag");
  }

  /** What the browser sends when the user types a value that is not a suggestion. */
  private void type(String value) {
    ComponentUtil.fireEvent(tag(), new ComboBoxBase.CustomValueSetEvent<>(tag(), true, value));
  }

  /** Stubs one tagged history entry per tag, oldest first. */
  private void tagged(DatabaseConnection connection, String... tags) {
    when(databaseStateReader.history(connection.id(), Integer.MAX_VALUE)).thenReturn(IntStream.range(0, tags.length)
        .mapToObj(index -> new HistoryEntry("dep-" + index, Instant.ofEpochSecond(index), 0L, FIRST,
            checksum(FIRST.id()), tags[index]))
        .toList());
  }

  private IntegerField count() {
    return $(IntegerField.class).id("rollback-count");
  }

  private Button button(String id) {
    return $(Button.class).id(id);
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<Row>, Row> grid() {
    return test((Grid<Row>) $(Grid.class).id("rollback-grid"));
  }

  private List<Component> cells() {
    GridTester<Grid<Row>, Row> grid = grid();
    return IntStream.range(0, grid.size()).mapToObj(row -> grid.getCellComponent(row, RollbackScopeList.ROW_COLUMN)).toList();
  }

  private List<String> states() {
    return cells().stream().map(cell -> cell.getElement().getAttribute("data-state")).toList();
  }

  private List<String> ids() {
    return IntStream.range(0, grid().size()).mapToObj(row -> grid().getRow(row).key().id()).toList();
  }

  private List<String> warnings() {
    return cells().stream().flatMap(RollbackViewTest::descendants)
        .filter(Span.class::isInstance).map(Span.class::cast)
        .filter(span -> "true".equals(span.getElement().getAttribute("data-warning")))
        .map(Span::getText)
        .toList();
  }

  private List<List<String>> sqlBlocks() {
    return cells().stream().map(cell -> descendants(cell).filter(CodeBlock.class::isInstance)
        .map(CodeBlock.class::cast).map(CodeBlock::code).toList()).toList();
  }

  private List<List<String>> sqlErrors() {
    return cells().stream().map(cell -> descendants(cell).filter(Span.class::isInstance).map(Span.class::cast)
        .map(span -> span.getElement().getAttribute("data-sql-error")).filter(code -> code != null).toList()).toList();
  }

  private static String identifier(ChangesetKey key) {
    return key.path() + "::" + key.id() + "::" + key.author();
  }

  private static Stream<Component> descendants(Component component) {
    return Stream.concat(Stream.of(component), component.getChildren().flatMap(RollbackViewTest::descendants));
  }

  private static ChangesetStatus applied(ChangesetKey key) {
    return new ChangesetStatus(key, checksum(key.id()), ChangesetState.DEPLOYED);
  }

  private static Checksum checksum(String value) {
    return new Checksum("LIQUIBASE", "9:" + value);
  }

  private static RollbackCandidate candidate(ChangesetKey key, boolean defined, boolean supported) {
    return new RollbackCandidate(key.path() + "::" + key.id() + "::" + key.author(), defined, supported);
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @Test
  void inputs_areLabelledGroupsInABottomAlignedRow_andTheScopeListIsHeadless() {
    navigate(RollbackView.class);

    assertThat($(Grid.class).id("rollback-grid").getClassNames()).contains("lbui-table--headless");
    assertThat($(RadioButtonGroup.class).id("rollback-target").getParent().orElseThrow().getParent().orElseThrow()
        .getElement().getClassList()).contains("lbui-target-bar", "lbui-target-bar--top");
    assertThat($(RadioButtonGroup.class).id("rollback-target").getParent().orElseThrow().getElement().getClassList())
        .contains("lbui-labelled");
    assertThat($(RadioButtonGroup.class).id("rollback-method").getParent().orElseThrow().getElement().getTextRecursively())
        .contains("Method");
    assertThat($(com.vaadin.flow.component.combobox.ComboBox.class).withId("rollback-tag").exists()).isFalse();
    // The count input has the same caption style as Method and Target connection, not a default field label.
    IntegerField count = $(IntegerField.class).id("rollback-count");
    assertThat(count.getLabel()).isNullOrEmpty();
    assertThat(count.getAriaLabel()).hasValue("Changesets to roll back");
    assertThat(count.getParent().orElseThrow().getClassNames()).contains("lbui-labelled");
    assertThat(count.getParent().orElseThrow().getElement().getTextRecursively()).contains("Changesets to roll back");
    test(method()).selectItem("By tag");
    assertThat($(com.vaadin.flow.component.combobox.ComboBox.class).id("rollback-tag").getWidth()).isEqualTo("380px");
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(RollbackView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
