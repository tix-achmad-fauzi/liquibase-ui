package io.github.liquibaseui.app.viewmodel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProjectStateViewModelTest {

  @Test
  void executionEnabled_whenPreviewNotOpened_isDisabled() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    viewModel.setProtectedEnvironment(false);

    assertFalse(viewModel.executionEnabledProperty().get());
    viewModel.markPreviewOpened();
    assertTrue(viewModel.executionEnabledProperty().get());
  }

  @Test
  void executionEnabled_whenProtected_requiresTypedConnectionMatch() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    viewModel.setProtectedEnvironment(true);
    viewModel.setExpectedConnectionName("orders-prod");
    viewModel.setTypedConnectionName("orders-stage");
    viewModel.markPreviewOpened();
    assertFalse(viewModel.executionEnabledProperty().get());

    viewModel.setTypedConnectionName("orders-prod");
    assertTrue(viewModel.executionEnabledProperty().get());
  }

  @Test
  void matrixCellSelection_whenRowsPresent_showsLiquibaseHistoryDetails() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    ProjectStateViewModel.MatrixRowView row = new ProjectStateViewModel.MatrixRowView(
        1,
        "changelog.yaml::demo::001",
        new LinkedHashMap<>(java.util.Map.of(
            "dev",
            new ProjectStateViewModel.MatrixCellView(
                "DEPLOYED",
                "State: DEPLOYED",
                "DATABASECHANGELOG key=changelog.yaml::demo::001"
            )
        ))
    );
    viewModel.setMatrixRows(List.of(row), List.of("dev"));
    viewModel.selectMatrixCell(row, "dev");

    String detail = viewModel.selectedMatrixCellDetailProperty().get();
    assertTrue(detail.contains("DATABASECHANGELOG"));
    assertTrue(detail.contains("DEPLOYED"));
  }

  @Test
  void matrixRows_whenLargeDatasetLoaded_retainsVirtualizableRowCount() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    List<ProjectStateViewModel.MatrixRowView> rows = java.util.stream.IntStream.range(0, 600)
        .mapToObj(index -> new ProjectStateViewModel.MatrixRowView(
            index,
            "changelog.yaml::demo::" + index,
            new LinkedHashMap<>(java.util.Map.of(
                "dev",
                new ProjectStateViewModel.MatrixCellView(
                    "PENDING",
                    "State: PENDING",
                    "DATABASECHANGELOG key=changelog.yaml::demo::" + index
                ),
                "stage",
                new ProjectStateViewModel.MatrixCellView(
                    "NOT_DEPLOYED",
                    "State: NOT_DEPLOYED",
                    "DATABASECHANGELOG key unavailable"
                )
            ))
        ))
        .toList();

    viewModel.setMatrixRows(rows, List.of("dev", "stage"));

    assertTrue(viewModel.matrixSummaryProperty().get().contains("Rows: 600"));
    assertTrue(viewModel.matrixRows().size() == 600);
  }

  @Test
  void overviewCards_whenMatrixRowsSet_updatesBreadcrumbAndLegendData() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    ProjectStateViewModel.MatrixRowView row = new ProjectStateViewModel.MatrixRowView(
        1,
        "changelog.yaml::demo::001",
        new LinkedHashMap<>(java.util.Map.of(
            "dev",
            new ProjectStateViewModel.MatrixCellView(
                "DEPLOYED",
                "State: DEPLOYED",
                "DATABASECHANGELOG key=changelog.yaml::demo::001"
            ),
            "stage",
            new ProjectStateViewModel.MatrixCellView(
                "PENDING",
                "State: PENDING",
                "DATABASECHANGELOG key=changelog.yaml::demo::001"
            )
        ))
    );

    viewModel.setMatrixRows(List.of(row), List.of("dev", "stage"));

    assertTrue(viewModel.overviewEnvironmentCards().size() == 2);
    assertTrue(viewModel.overviewBreadcrumbProperty().get().contains("dev -> stage"));
    assertTrue(viewModel.overviewLegendItems().size() == 6);
  }

  @Test
  void changelogEntries_whenLoaded_mapRollbackStatesForDdlAndDml() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    List<NormalizedChangeset> ddl = List.of(
        new NormalizedChangeset(
            0,
            new ChangesetKey(Path.of("db/orders/ddl/changelog.yaml"), "demo", "001"),
            new Checksum("LIQUIBASE", "8:abc"),
            Set.of("dev"),
            Set.of("release"),
            true
        ),
        new NormalizedChangeset(
            1,
            new ChangesetKey(Path.of("db/orders/ddl/changelog.yaml"), "demo", "002"),
            new Checksum("LIQUIBASE", "8:def"),
            Set.of(),
            Set.of(),
            false
        )
    );

    viewModel.setDdlChangelogFromNormalized(ddl);
    viewModel.setDmlChangelogFromNormalized(List.of(ddl.getFirst()));

    assertEquals(2, viewModel.ddlChangelogEntries().size());
    assertEquals("defined", viewModel.ddlChangelogEntries().get(0).rollback());
    assertEquals("none defined", viewModel.ddlChangelogEntries().get(1).rollback());
    assertEquals(1, viewModel.dmlChangelogEntries().size());
  }

  @Test
  void promoteGateRows_whenSet_updatesSummaryAndKeepsPreviewGateForExecution() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    viewModel.setPromoteGateRows(List.of(
        new ProjectStateViewModel.GateRowView(1, "Continuity", "PASS", "OK"),
        new ProjectStateViewModel.GateRowView(2, "Target drift", "BLOCKED", "Checksum mismatch")
    ));

    assertTrue(viewModel.promoteSummaryProperty().get().contains("2 total"));
    assertTrue(viewModel.promoteSummaryProperty().get().contains("1 blocked"));
    assertFalse(viewModel.executionEnabledProperty().get());
    viewModel.markPreviewOpened();
    assertTrue(viewModel.executionEnabledProperty().get());
  }

  @Test
  void dataFixRunState_whenRowsSelected_requiresPreviewBeforeRunIsEnabled() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    viewModel.setSelectedDataFixCount(2);

    assertFalse(viewModel.dataFixRunEnabledProperty().get());
    assertTrue(viewModel.dataFixRunLabelProperty().get().contains("(2)"));

    viewModel.markPreviewOpened();
    assertTrue(viewModel.dataFixRunEnabledProperty().get());
  }

  @Test
  void rollbackRunState_whenUnsupportedRowsPresent_blocksExecutionWithHonestyFooter() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    viewModel.setRollbackRows(List.of(
        new ProjectStateViewModel.RollbackRowView(1, "c1", "rollback-1", true, true, ""),
        new ProjectStateViewModel.RollbackRowView(2, "c2", "", false, false, "rollback undefined")
    ));
    viewModel.markPreviewOpened();

    assertFalse(viewModel.rollbackExecuteEnabledProperty().get());
    assertTrue(viewModel.rollbackHonestyFooterProperty().get().contains("blocked"));

    viewModel.setRollbackRows(List.of(
        new ProjectStateViewModel.RollbackRowView(1, "c1", "rollback-1", true, true, "")
    ));

    assertTrue(viewModel.rollbackExecuteEnabledProperty().get());
  }

  @Test
  void auditExport_whenEventsLoaded_outputsCsvAndJson() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    AuditRepository.AuditEvent event = new AuditRepository.AuditEvent(
        OperationId.random(),
        ConnectionId.random(),
        "OPERATION_SUCCEEDED",
        true,
        "completed",
        Instant.parse("2026-08-30T12:00:00Z"),
        "tester",
        1,
        "project-id",
        "project-name",
        "env-id",
        "prod",
        "connection",
        "logical-db",
        "DDL_PROMOTION",
        "[{\"id\":\"001\"}]",
        "SELECT 1;",
        "sha",
        null,
        null,
        null,
        "approved",
        null,
        null,
        "0.1.0",
        10L
    );
    viewModel.setAuditEvents(List.of(event));

    String csv = viewModel.exportAuditAsCsv();
    String json = viewModel.exportAuditAsJson();

    assertTrue(csv.contains("timestamp,os_user,project,environment,connection,operation"));
    assertTrue(csv.contains("DDL_PROMOTION"));
    assertTrue(json.contains("\"schemaVersion\":\"v2\""));
    assertTrue(json.contains("\"operation\":\"DDL_PROMOTION\""));
    assertNotNull(viewModel.auditExportContentProperty().get());
  }

  @Test
  void auditRows_whenOperationStarted_mapsOutcomeToPreview() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    AuditRepository.AuditEvent event = new AuditRepository.AuditEvent(
        OperationId.random(),
        ConnectionId.random(),
        "OPERATION_STARTED",
        false,
        "started",
        Instant.parse("2026-08-30T12:00:00Z"),
        "tester",
        0,
        "project-id",
        "project-name",
        "env-id",
        "dev",
        "connection",
        "logical-db",
        "DDL_PROMOTION",
        "[]",
        "SELECT 1;",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        "0.1.0",
        10L
    );

    viewModel.setAuditEvents(List.of(event));

    assertEquals("PREVIEW", viewModel.auditRows().getFirst().outcome());
  }

  @Test
  void gitStatus_whenBranchAndUncommittedChangesPresent_exposesVisibleBadges() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();

    viewModel.setGitStatus(new GitStatusPort.GitStatus(Optional.of("main"), 2, true));

    assertEquals("main", viewModel.gitBranchProperty().get());
    assertTrue(viewModel.gitBranchVisibleProperty().get());
    assertEquals(2, viewModel.gitUncommittedCountProperty().get());
    assertTrue(viewModel.gitUncommittedVisibleProperty().get());
  }

  @Test
  void gitStatus_whenRepositoryUnavailable_hidesBothBadges() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();

    viewModel.setGitStatus(new GitStatusPort.GitStatus(Optional.empty(), 0, false));

    assertTrue(viewModel.gitBranchProperty().get().isEmpty());
    assertFalse(viewModel.gitBranchVisibleProperty().get());
    assertEquals(0, viewModel.gitUncommittedCountProperty().get());
    assertFalse(viewModel.gitUncommittedVisibleProperty().get());
  }
}
