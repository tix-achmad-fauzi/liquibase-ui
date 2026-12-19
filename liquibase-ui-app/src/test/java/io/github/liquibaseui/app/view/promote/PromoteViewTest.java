package io.github.liquibaseui.app.view.promote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.app.ui.TypedConfirmationField;
import io.github.liquibaseui.app.view.promote.GateRows.GateRow;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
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
import io.github.liquibaseui.core.port.ApprovalPolicy.ApprovalDecision;
import io.github.liquibaseui.core.port.ApprovalPolicy;
import io.github.liquibaseui.core.port.AuditRepository.AuditEvent;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.ChangelogInspector;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.stream.IntStream;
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
 * AC14 on Promote DDL: gate rows with evidence, the blocked gate disabling Promote, an override only
 * with a reason (audited), the approval chip, and the PASS → preview → execute path, as an OPERATOR.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(PromoteViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class PromoteViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-promote");
  private static final Path CHANGELOG = Path.of("ddl/changelog.yaml");
  private static final String REASON = "Hotfix approved in CAB-1234";

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private ChangelogInspector changelogInspector;

  @MockitoBean
  private DatabaseStateReader databaseStateReader;

  @MockitoBean
  private MigrationEngine migrationEngine;

  @MockitoBean
  private AuditRepository auditRepository;

  @MockitoBean
  private ApprovalPolicy approvalPolicy;

  @Autowired
  private ApplicationContext context;

  private final List<NormalizedChangeset> changesets =
      IntStream.range(0, 4).mapToObj(PromoteViewTest::changeset).toList();
  private DatabaseConnection dev;
  private DatabaseConnection staging;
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
  void pipelineDevStagingProd() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    when(changelogInspector.inspect(any(), any(), eq(CHANGELOG))).thenReturn(changesets);
    when(approvalPolicy.evaluate(any())).thenReturn(ApprovalDecision.approved("No approval required"));
    when(migrationEngine.preview(any())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return "-- update-count-sql " + plan.eligibleChangesetCount() + "\nCREATE TABLE shipments (id BIGINT);";
    });
    when(migrationEngine.execute(any(), anyString())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return new ExecutionResult(plan.id(), true, "Liquibase update completed", Instant.now());
    });
    Path root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", new ChangelogRoots(CHANGELOG, null));
    Environment devEnvironment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment stagingEnvironment = new Environment(EnvironmentId.random(), "staging", new EnvironmentRank(2), false);
    Environment prodEnvironment = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(3), true);
    dev = connection("orders@dev", devEnvironment, orders);
    staging = connection("orders@staging", stagingEnvironment, orders);
    prod = connection("orders@prod", prodEnvironment, orders);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(prodEnvironment, devEnvironment, stagingEnvironment), List.of(orders), List.of(dev, staging, prod));
    context.getBean(ProjectSession.class).open(project, root);

    // dev has all four, staging the first two, prod the first two: staging can take 2; prod is blocked at c-2.
    statuses(dev, 0, 1, 2, 3);
    statuses(staging, 0, 1);
    statuses(prod, 0, 1);
  }

  @Test
  void targetsByRank_defaultToTheFirstGatedEnvironment_withItsGateSource() {
    navigate(PromoteView.class);

    assertThat(test(targets()).getSelected().environment().name()).isEqualTo("staging");
    assertThat(targets().getListDataView().getItems().map(target -> target.environment().name()))
        .containsExactly("dev", "staging", "production");
    assertThat($(Span.class).id("promote-gate-source").getText()).isEqualTo("Gate source: orders@dev (rank 1)");

    test(targets()).selectItem("dev");

    assertThat($(Span.class).id("promote-gate-source").getText()).isEqualTo("No gate: dev has the lowest rank.");
    assertThat(kinds()).containsExactly("ALREADY_THERE", "ALREADY_THERE", "ALREADY_THERE", "ALREADY_THERE");
    assertThat($(Paragraph.class).id("promote-prefix-text").getText())
        .isEqualTo("Nothing to promote: orders@dev already has every changeset the gate allows.");
    assertThat(button("preview-run").isEnabled()).isFalse();
  }

  @Test
  void passingGate_previewThenExecute_promotesTheEligibleCount_andAuditsTheOperator() {
    navigate(PromoteView.class);

    assertThat($(Span.class).id("promote-prefix-count").getText()).isEqualTo("2 of 4 changesets");
    assertThat(kinds()).containsExactly("ALREADY_THERE", "ALREADY_THERE", "PROMOTABLE", "PROMOTABLE");
    assertThat(evidence(2)).isEqualTo("Deployed in orders@dev, checksum matches. Inside the promotable prefix.");
    assertThat(button("preview-execute").getText()).isEqualTo("Promote 2 changeset(s)");
    assertThat(button("preview-execute").isEnabled()).as("not previewed").isFalse();

    test(button("preview-run")).click();
    assertThat($(Pre.class).id("preview-sql").getText()).startsWith("-- update-count-sql 2");
    test(button("preview-execute")).click();

    ArgumentCaptor<OperationPlan> executed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).execute(executed.capture(), anyString());
    assertThat(executed.getValue().type()).isEqualTo(OperationType.DDL_PROMOTION);
    assertThat(executed.getValue().eligibleChangesetCount()).isEqualTo(2);
    assertThat(executed.getValue().connectionId()).isEqualTo(staging.id());
    assertThat(executed.getValue().overrideReason()).isNull();
    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, times(2)).append(events.capture());
    assertThat(events.getAllValues()).extracting(AuditEvent::actor).containsOnly("olivia");
    assertThat(test($(Notification.class).last()).getText()).startsWith("Executed. Audit id: ");
  }

  @Test
  void emptyTag_plansWithoutATag() {
    navigate(PromoteView.class);

    test(button("preview-run")).click();
    test(button("preview-execute")).click();

    assertThat(executedPlan().promotionTag()).isNull();
  }

  @Test
  void validTag_reachesThePreviewAndTheExecutedPlan_thenIsCleared() {
    navigate(PromoteView.class);
    test(tagField()).setValue("release-1");

    test(button("preview-run")).click();
    test(button("preview-execute")).click();

    ArgumentCaptor<OperationPlan> previewed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).preview(previewed.capture());
    assertThat(previewed.getValue().promotionTag()).isEqualTo("release-1");
    assertThat(executedPlan().promotionTag()).isEqualTo("release-1");
    assertThat(tagField().getValue()).isEmpty();
  }

  @Test
  void invalidTag_marksTheField_andDisablesPreview() {
    navigate(PromoteView.class);

    test(tagField()).setValue("rel 1");

    assertThat(tagField().isInvalid()).isTrue();
    assertThat(button("preview-run").isEnabled()).isFalse();

    test(tagField()).setValue("rel-1");

    assertThat(tagField().isInvalid()).isFalse();
    assertThat(button("preview-run").isEnabled()).isTrue();
  }

  @Test
  void editingTheTagAfterAPreview_discardsThePlan() {
    navigate(PromoteView.class);
    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).isTrue();

    test(tagField()).setValue("release-2");

    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat($(Pre.class).withId("preview-sql").exists()).isFalse();
  }

  @Test
  void editingTheTagWhileThePreviewRuns_discardsThatPlan() {
    navigate(PromoteView.class);
    TextField field = tagField();
    doAnswer(invocation -> {
      field.setValue("release-3");
      return "CREATE TABLE shipments (id BIGINT);";
    }).when(migrationEngine).preview(any());

    test(button("preview-run")).click();

    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat(button("preview-run").isEnabled()).isTrue();
  }

  @Test
  void blockedGate_disablesPromote_andOffersAnOverride() {
    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    assertThat($(Span.class).id("promote-prefix-count").getText()).isEqualTo("0 of 4 changesets");
    assertThat($(Paragraph.class).id("promote-prefix-text").getText()).startsWith("Blocked at c-2: nothing can be promoted");
    assertThat(kinds()).containsExactly("ALREADY_THERE", "ALREADY_THERE", "NOT_IN_PREDECESSOR", "BLOCKED");
    assertThat(evidence(3)).startsWith("Blocked by the gate at c-2.");
    assertThat(button("preview-run").isEnabled()).isFalse();
    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat(button("promote-override").isVisible()).isTrue();
    verify(migrationEngine, never()).preview(any());
  }

  @Test
  void overrideWithoutReason_isRejected_andTheGateStaysClosed() {
    navigate(PromoteView.class);
    test(targets()).selectItem("production");
    test(button("promote-override")).click();

    test(button("promote-override-confirm")).click();
    TextArea reason = $(TextArea.class).id("promote-override-reason");
    assertThat(reason.isInvalid()).isTrue();
    assertThat(reason.getErrorMessage()).isEqualTo("Enter a reason of 20-1000 characters.");
    test(reason).setValue("too short");
    test(button("promote-override-confirm")).click();

    assertThat($(Dialog.class).id("promote-override-dialog").isOpened()).isTrue();
    assertThat($(Span.class).id("promote-prefix-count").getText()).isEqualTo("0 of 4 changesets");
    assertThat(button("preview-run").isEnabled()).isFalse();
  }

  @Test
  void overrideWithReason_opensTheGate_andTheReasonIsAuditedWithTheTypedConfirmation() {
    navigate(PromoteView.class);
    test(targets()).selectItem("production");
    test(button("promote-override")).click();
    test($(TextArea.class).id("promote-override-reason")).setValue("  " + REASON + "  ");
    test(button("promote-override-confirm")).click();

    assertThat($(Span.class).id("promote-prefix-count").getText()).isEqualTo("2 of 4 changesets");
    assertThat($(Paragraph.class).id("promote-prefix-text").getText()).endsWith("Reason: " + REASON);
    assertThat(kinds()).containsExactly("ALREADY_THERE", "ALREADY_THERE", "PROMOTABLE", "PROMOTABLE");
    assertThat($(Button.class).withId("promote-override").exists()).isFalse();
    assertThat($(Pill.class).id("preview-protected").isVisible()).isTrue();

    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).as("protected: name not typed").isFalse();
    test($(TypedConfirmationField.class).id("preview-confirmation")).setValue("orders@prod");
    test(button("preview-execute")).click();

    ArgumentCaptor<OperationPlan> executed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).execute(executed.capture(), anyString());
    assertThat(executed.getValue().overrideReason()).isEqualTo(REASON);
    assertThat(executed.getValue().eligibleChangesetCount()).isEqualTo(2);
    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, times(2)).append(events.capture());
    assertThat(events.getValue().overrideReason()).isEqualTo(REASON);
    assertThat($(Span.class).id("promote-prefix-count").getText()).as("override ends after execution")
        .isEqualTo("0 of 4 changesets");
  }

  @Test
  void removeOverride_restoresTheBlockedGate() {
    navigate(PromoteView.class);
    test(targets()).selectItem("production");
    test(button("promote-override")).click();
    test($(TextArea.class).id("promote-override-reason")).setValue(REASON);
    test(button("promote-override-confirm")).click();

    test(button("promote-override-remove")).click();

    assertThat($(Span.class).id("promote-prefix-count").getText()).isEqualTo("0 of 4 changesets");
    assertThat(button("preview-run").isEnabled()).isFalse();
  }

  @Test
  void blockedAfterAPrefix_promotesOnlyThePrefix() {
    statuses(prod, 0);

    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    assertThat($(Span.class).id("promote-prefix-count").getText()).isEqualTo("1 of 4 changesets");
    assertThat(kinds()).containsExactly("ALREADY_THERE", "PROMOTABLE", "NOT_IN_PREDECESSOR", "BLOCKED");
    assertThat(button("preview-run").isEnabled()).isTrue();
    assertThat(button("promote-override").isVisible()).isTrue();
  }

  @Test
  void driftOnTarget_blocksWithoutOverride() {
    when(databaseStateReader.status(prod.id())).thenReturn(List.of(deployed(0),
        new ChangesetStatus(changesets.get(1).key(), new Checksum("LIQUIBASE", "9:hotfix"), ChangesetState.DEPLOYED)));

    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    assertThat(kinds()).containsExactly("ALREADY_THERE", "TARGET_DRIFT", "BLOCKED", "BLOCKED");
    assertThat($(Button.class).withId("promote-override").exists()).isFalse();
    assertThat(button("preview-run").isEnabled()).isFalse();
  }

  @Test
  void protectedTarget_showsTheBanner_andAnUnprotectedOneDoesNot() {
    navigate(PromoteView.class);
    test(targets()).selectItem("production");
    assertThat($(Banner.class).withId("promote-protected-banner").exists()).isTrue();

    test(targets()).selectItem("staging");
    assertThat($(Banner.class).withId("promote-protected-banner").exists()).isFalse();
  }

  @Test
  void blockedGate_offersOverrideOnTheBoundaryRow_andItOpensTheSameDialog() {
    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    test(rowButton("lbui-gate-override")).click();

    assertThat($(Dialog.class).id("promote-override-dialog").isOpened()).isTrue();
  }

  @Test
  void driftedRow_offersViewDiff_withTheRecordedAndCurrentChecksum() {
    when(databaseStateReader.status(prod.id())).thenReturn(List.of(deployed(0),
        new ChangesetStatus(changesets.get(1).key(), new Checksum("LIQUIBASE", "9:hotfix"), ChangesetState.DEPLOYED)));
    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    test(rowButton("lbui-gate-diff")).click();

    Dialog dialog = $(Dialog.class).id("promote-diff-dialog");
    assertThat(dialog.isOpened()).isTrue();
    assertThat(dialog.getElement().getOuterHTML()).contains("9:hotfix").contains("9:sum-1")
        .contains("lbui-diff-side--recorded").contains("lbui-diff-side--current");
  }

  @Test
  void prefixCard_hasNoHeaderStrip_andHoldsTheActions() {
    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    Div card = $(Div.class).id("promote-prefix");
    assertThat(card.hasClassName("lbui-prefix-card")).isTrue();
    assertThat(descendants(card)).noneMatch(component -> component instanceof com.vaadin.flow.component.card.Card);
    assertThat(descendants(card)).contains($(Button.class).id("preview-run"), $(Button.class).id("preview-execute"),
        $(Button.class).id("promote-override"));
    assertThat(card.getElement().getTextRecursively()).contains("Promotable prefix");
  }

  @Test
  void gateList_isHeadless_andViewDiffIsASmallSecondaryButton() {
    when(databaseStateReader.status(prod.id())).thenReturn(List.of(deployed(0),
        new ChangesetStatus(changesets.get(1).key(), new Checksum("LIQUIBASE", "9:hotfix"), ChangesetState.DEPLOYED)));
    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    assertThat($(Grid.class).id("promote-gate-grid").getClassNames()).contains("lbui-table--headless");
    assertThat(rowButton("lbui-gate-diff").getThemeNames()).contains("small").doesNotContain("tertiary");
  }

  @Test
  void targetCaption_isSentenceCase_andTheTagFieldKeepsItsNaturalWidth() {
    navigate(PromoteView.class);

    assertThat(descendants($(Div.class).id("promote-protected").getParent().orElseThrow())
        .anyMatch(component -> component.hasClassName("lbui-caption"))).isTrue();
    assertThat($(TextField.class).id("promote-tag").getWidth()).isEqualTo("380px");
  }

  @Test
  void unreadablePredecessor_blocksWithoutFailingThePage() {
    when(databaseStateReader.status(staging.id())).thenThrow(new CoreException(ErrorCode.HOST_UNREACHABLE, "down"));

    navigate(PromoteView.class);
    test(targets()).selectItem("production");

    assertThat($(Paragraph.class).id("promote-prefix-text").getText())
        .isEqualTo("The gate source orders@staging cannot be read, so nothing can be promoted. This block cannot be overridden.");
    assertThat(kinds()).containsExactly("ALREADY_THERE", "ALREADY_THERE", "BLOCKED", "BLOCKED");
    assertThat($(Button.class).withId("promote-override").exists()).isFalse();
    assertThat(button("preview-run").isEnabled()).isFalse();
  }

  @Test
  void withheldApproval_showsTheChip_andKeepsPromoteDisabled() {
    when(approvalPolicy.evaluate(any())).thenReturn(ApprovalDecision.denied("Needs a second reviewer"));
    navigate(PromoteView.class);

    test(button("preview-run")).click();

    assertThat($(Badge.class).id("promote-approval").getText()).isEqualTo("Awaiting approval");
    assertThat(button("preview-execute").isEnabled()).isFalse();
  }

  @Test
  void pageTitleAndTranslations() {
    PromoteView view = navigate(PromoteView.class);

    assertThat(view.getPageTitle()).isEqualTo("Promote DDL · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!promote").doesNotContain("!preview");
    assertThat($(Badge.class).withId("promote-approval").exists()).isFalse();
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void statuses(DatabaseConnection connection, int... applied) {
    when(databaseStateReader.status(connection.id()))
        .thenReturn(IntStream.of(applied).mapToObj(this::deployed).toList());
  }

  private ChangesetStatus deployed(int index) {
    return new ChangesetStatus(changesets.get(index).key(), changesets.get(index).checksum(), ChangesetState.DEPLOYED);
  }

  @SuppressWarnings("unchecked")
  private RadioButtonGroup<PromoteLoader.Target> targets() {
    return (RadioButtonGroup<PromoteLoader.Target>) $(RadioButtonGroup.class).id("promote-target");
  }

  private TextField tagField() {
    return $(TextField.class).id("promote-tag");
  }

  private OperationPlan executedPlan() {
    ArgumentCaptor<OperationPlan> executed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).execute(executed.capture(), anyString());
    return executed.getValue();
  }

  private Button button(String id) {
    return $(Button.class).id(id);
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<GateRow>, GateRow> gate() {
    return test((Grid<GateRow>) $(Grid.class).id("promote-gate-grid"));
  }

  private List<String> kinds() {
    GridTester<Grid<GateRow>, GateRow> grid = gate();
    return IntStream.range(0, grid.size())
        .mapToObj(row -> grid.getCellComponent(row, GateList.ROW_COLUMN).getElement().getAttribute("data-kind"))
        .toList();
  }

  /** The one button with {@code className} among the gate rows (grid cells are not in the UI tree). */
  private Button rowButton(String className) {
    GridTester<Grid<GateRow>, GateRow> grid = gate();
    return IntStream.range(0, grid.size())
        .mapToObj(row -> grid.getCellComponent(row, GateList.ROW_COLUMN))
        .flatMap(PromoteViewTest::descendants)
        .filter(Button.class::isInstance).map(Button.class::cast)
        .filter(button -> button.hasClassName(className))
        .findFirst().orElseThrow();
  }

  private static java.util.stream.Stream<com.vaadin.flow.component.Component> descendants(
      com.vaadin.flow.component.Component component) {
    return java.util.stream.Stream.concat(java.util.stream.Stream.of(component),
        component.getChildren().flatMap(PromoteViewTest::descendants));
  }

  private String evidence(int row) {
    return descendants(gate().getCellComponent(row, GateList.ROW_COLUMN))
        .filter(component -> component.getElement().hasAttribute("data-evidence"))
        .findFirst().orElseThrow().getElement().getTextRecursively();
  }

  private static NormalizedChangeset changeset(int index) {
    return new NormalizedChangeset(index, new ChangesetKey(CHANGELOG, "a.novak", "c-" + index),
        new Checksum("LIQUIBASE", "9:sum-" + index), Set.of(), Set.of(), true, "createTable", false);
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(PromoteView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
