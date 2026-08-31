package io.github.liquibaseui.app.viewmodel;

import io.github.liquibaseui.core.domain.overview.MatrixCell;
import io.github.liquibaseui.core.domain.overview.MatrixRow;
import io.github.liquibaseui.core.domain.overview.MatrixSnapshot;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.stereotype.Component;

@Component
public class ProjectStateViewModel {

  private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC);
  private static final String MATRIX_DEFAULT_DETAIL = "Select a matrix cell to view DATABASECHANGELOG details.";
  private static final String OVERVIEW_DEFAULT_BREADCRUMB = "No logical database selected";

  private final StringProperty projectName = new SimpleStringProperty("No project loaded");
  private final StringProperty selectedConnection = new SimpleStringProperty("No connection selected");
  private final StringProperty status = new SimpleStringProperty("Idle");
  private final StringProperty expectedConnectionName = new SimpleStringProperty("");
  private final StringProperty typedConnectionName = new SimpleStringProperty("");
  private final StringProperty overrideReason = new SimpleStringProperty("");
  private final BooleanProperty previewOpened = new SimpleBooleanProperty(false);
  private final BooleanProperty protectedEnvironment = new SimpleBooleanProperty(false);
  private final ReadOnlyBooleanWrapper executionEnabled = new ReadOnlyBooleanWrapper(false);
  private final ObservableList<String> matrixEnvironmentNames = FXCollections.observableArrayList();
  private final ObservableList<MatrixRowView> matrixRows = FXCollections.observableArrayList();
  private final ObservableList<EnvironmentCardView> overviewEnvironmentCards = FXCollections.observableArrayList();
  private final ObservableList<String> overviewLegendItems = FXCollections.observableArrayList(
      "Deployed",
      "Pending",
      "Not deployed",
      "Failed",
      "Checksum drift",
      "Blocked by gate"
  );
  private final ReadOnlyStringWrapper matrixSummary = new ReadOnlyStringWrapper("Rows: 0, environments: 0");
  private final ReadOnlyStringWrapper selectedMatrixCellDetail = new ReadOnlyStringWrapper(MATRIX_DEFAULT_DETAIL);
  private final ReadOnlyStringWrapper overviewBreadcrumb = new ReadOnlyStringWrapper(OVERVIEW_DEFAULT_BREADCRUMB);
  private final ObservableList<AuditRowView> auditRows = FXCollections.observableArrayList();
  private final ReadOnlyStringWrapper auditSummary = new ReadOnlyStringWrapper("Audit rows: 0");
  private final StringProperty auditExportContent = new SimpleStringProperty("");
  private final ObservableList<ChangelogEntryView> ddlChangelogEntries = FXCollections.observableArrayList();
  private final ObservableList<ChangelogEntryView> dmlChangelogEntries = FXCollections.observableArrayList();
  private final ObservableList<GateRowView> promoteGateRows = FXCollections.observableArrayList();
  private final ObservableList<String> promoteTargets = FXCollections.observableArrayList();
  private final ReadOnlyStringWrapper promoteSummary = new ReadOnlyStringWrapper("No promotion gates evaluated");
  private final BooleanProperty approvalGranted = new SimpleBooleanProperty(true);
  private final ReadOnlyStringWrapper approvalStatus = new ReadOnlyStringWrapper("Approval not required");
  private final IntegerProperty selectedDataFixCount = new SimpleIntegerProperty(0);
  private final ReadOnlyStringWrapper dataFixRunLabel = new ReadOnlyStringWrapper("Run selected (0)");
  private final ReadOnlyBooleanWrapper dataFixRunEnabled = new ReadOnlyBooleanWrapper(false);
  private final ObservableList<String> rollbackMethodPills = FXCollections.observableArrayList("Tag", "Count", "Date");
  private final ObservableList<RollbackRowView> rollbackRows = FXCollections.observableArrayList();
  private final ReadOnlyStringWrapper rollbackHonestyFooter = new ReadOnlyStringWrapper("Rollback coverage depends on engine capabilities.");
  private final ReadOnlyBooleanWrapper rollbackExecuteEnabled = new ReadOnlyBooleanWrapper(false);
  private final ReadOnlyStringWrapper gitBranch = new ReadOnlyStringWrapper("");
  private final ReadOnlyIntegerWrapper gitUncommittedCount = new ReadOnlyIntegerWrapper(0);
  private final ReadOnlyBooleanWrapper gitBranchVisible = new ReadOnlyBooleanWrapper(false);
  private final ReadOnlyBooleanWrapper gitUncommittedVisible = new ReadOnlyBooleanWrapper(false);

  public ProjectStateViewModel() {
    executionEnabled.bind(Bindings.createBooleanBinding(() -> {
      if (!previewOpened.get()) {
        return false;
      }
      if (!protectedEnvironment.get()) {
        return approvalGranted.get();
      }
      return expectedConnectionName.get().equals(typedConnectionName.get()) && approvalGranted.get();
    }, previewOpened, protectedEnvironment, expectedConnectionName, typedConnectionName, approvalGranted));
    dataFixRunEnabled.bind(Bindings.createBooleanBinding(
        () -> selectedDataFixCount.get() > 0 && executionEnabled.get(),
        selectedDataFixCount,
        executionEnabled
    ));
    dataFixRunLabel.bind(Bindings.createStringBinding(
        () -> "Run selected (" + selectedDataFixCount.get() + ")",
        selectedDataFixCount
    ));
    rollbackExecuteEnabled.bind(Bindings.createBooleanBinding(() -> {
      if (!previewOpened.get() || rollbackRows.isEmpty()) {
        return false;
      }
      return rollbackRows.stream().allMatch(row -> row.rollbackDefined() && row.rollbackSupported());
    }, previewOpened, rollbackRows));
  }

  public StringProperty projectNameProperty() {
    return projectName;
  }

  public StringProperty selectedConnectionProperty() {
    return selectedConnection;
  }

  public StringProperty statusProperty() {
    return status;
  }

  public void setProjectName(String value) {
    projectName.set(value);
  }

  public void setSelectedConnection(String value) {
    selectedConnection.set(value);
  }

  public void setStatus(String value) {
    status.set(value);
  }

  public void markPreviewOpened() {
    previewOpened.set(true);
  }

  public void resetPreviewOpened() {
    previewOpened.set(false);
  }

  public BooleanProperty previewOpenedProperty() {
    return previewOpened;
  }

  public BooleanProperty protectedEnvironmentProperty() {
    return protectedEnvironment;
  }

  public void setProtectedEnvironment(boolean value) {
    protectedEnvironment.set(value);
  }

  public StringProperty expectedConnectionNameProperty() {
    return expectedConnectionName;
  }

  public void setExpectedConnectionName(String value) {
    expectedConnectionName.set(value == null ? "" : value);
  }

  public StringProperty typedConnectionNameProperty() {
    return typedConnectionName;
  }

  public void setTypedConnectionName(String value) {
    typedConnectionName.set(value == null ? "" : value);
  }

  public StringProperty overrideReasonProperty() {
    return overrideReason;
  }

  public void setOverrideReason(String value) {
    overrideReason.set(value == null ? "" : value);
  }

  public ReadOnlyBooleanProperty executionEnabledProperty() {
    return executionEnabled.getReadOnlyProperty();
  }

  public ObservableList<String> matrixEnvironmentNames() {
    return matrixEnvironmentNames;
  }

  public ObservableList<MatrixRowView> matrixRows() {
    return matrixRows;
  }

  public ObservableList<EnvironmentCardView> overviewEnvironmentCards() {
    return overviewEnvironmentCards;
  }

  public ObservableList<String> overviewLegendItems() {
    return overviewLegendItems;
  }

  public ReadOnlyStringProperty matrixSummaryProperty() {
    return matrixSummary.getReadOnlyProperty();
  }

  public ReadOnlyStringProperty selectedMatrixCellDetailProperty() {
    return selectedMatrixCellDetail.getReadOnlyProperty();
  }

  public ReadOnlyStringProperty overviewBreadcrumbProperty() {
    return overviewBreadcrumb.getReadOnlyProperty();
  }

  public void setOverviewBreadcrumb(String value) {
    if (value == null || value.trim().isEmpty()) {
      overviewBreadcrumb.set(OVERVIEW_DEFAULT_BREADCRUMB);
      return;
    }
    overviewBreadcrumb.set(value.trim());
  }

  public void setMatrixSnapshot(MatrixSnapshot snapshot) {
    Objects.requireNonNull(snapshot, "snapshot is required");
    List<String> environmentNames = snapshot.rows().isEmpty()
        ? List.of()
        : new ArrayList<>(snapshot.rows().getFirst().cellsByEnvironment().keySet());
    List<MatrixRowView> rowViews = snapshot.rows().stream()
        .map(row -> toMatrixRowView(row, environmentNames))
        .toList();
    setMatrixRows(rowViews, environmentNames);
  }

  public void setMatrixRows(List<MatrixRowView> rows, List<String> environmentNames) {
    Objects.requireNonNull(rows, "rows are required");
    Objects.requireNonNull(environmentNames, "environmentNames are required");
    matrixRows.setAll(rows);
    matrixEnvironmentNames.setAll(environmentNames);
    matrixSummary.set("Rows: " + matrixRows.size() + ", environments: " + matrixEnvironmentNames.size());
    if (matrixRows.isEmpty()) {
      selectedMatrixCellDetail.set(MATRIX_DEFAULT_DETAIL);
    }
    rebuildOverviewCards();
  }

  public void selectMatrixCell(MatrixRowView row, String environmentName) {
    Objects.requireNonNull(row, "row is required");
    Objects.requireNonNull(environmentName, "environmentName is required");
    MatrixCellView cell = row.cellsByEnvironment().get(environmentName);
    if (cell == null) {
      selectedMatrixCellDetail.set(
          "Environment " + environmentName + " has no DATABASECHANGELOG row for " + row.changesetKeyDisplay()
      );
      return;
    }
    selectedMatrixCellDetail.set(
        environmentName + " | " + row.changesetKeyDisplay() + " | " + cell.state() + " | " + cell.historyRow()
    );
  }

  public ObservableList<AuditRowView> auditRows() {
    return auditRows;
  }

  public ObservableList<ChangelogEntryView> ddlChangelogEntries() {
    return ddlChangelogEntries;
  }

  public ObservableList<ChangelogEntryView> dmlChangelogEntries() {
    return dmlChangelogEntries;
  }

  public ObservableList<GateRowView> promoteGateRows() {
    return promoteGateRows;
  }

  public ObservableList<String> promoteTargets() {
    return promoteTargets;
  }

  public ReadOnlyStringProperty promoteSummaryProperty() {
    return promoteSummary.getReadOnlyProperty();
  }

  public BooleanProperty approvalGrantedProperty() {
    return approvalGranted;
  }

  public ReadOnlyStringProperty approvalStatusProperty() {
    return approvalStatus.getReadOnlyProperty();
  }

  public ReadOnlyStringProperty dataFixRunLabelProperty() {
    return dataFixRunLabel.getReadOnlyProperty();
  }

  public ReadOnlyBooleanProperty dataFixRunEnabledProperty() {
    return dataFixRunEnabled.getReadOnlyProperty();
  }

  public ObservableList<String> rollbackMethodPills() {
    return rollbackMethodPills;
  }

  public ObservableList<RollbackRowView> rollbackRows() {
    return rollbackRows;
  }

  public ReadOnlyStringProperty rollbackHonestyFooterProperty() {
    return rollbackHonestyFooter.getReadOnlyProperty();
  }

  public ReadOnlyBooleanProperty rollbackExecuteEnabledProperty() {
    return rollbackExecuteEnabled.getReadOnlyProperty();
  }

  public ReadOnlyStringProperty gitBranchProperty() {
    return gitBranch.getReadOnlyProperty();
  }

  public ReadOnlyIntegerProperty gitUncommittedCountProperty() {
    return gitUncommittedCount.getReadOnlyProperty();
  }

  public ReadOnlyBooleanProperty gitBranchVisibleProperty() {
    return gitBranchVisible.getReadOnlyProperty();
  }

  public ReadOnlyBooleanProperty gitUncommittedVisibleProperty() {
    return gitUncommittedVisible.getReadOnlyProperty();
  }

  public void setGitStatus(GitStatusPort.GitStatus status) {
    Objects.requireNonNull(status, "status is required");
    String branch = status.branch().map(String::trim).orElse("");
    gitBranch.set(branch);
    gitUncommittedCount.set(status.uncommittedCount());
    gitBranchVisible.set(!branch.isEmpty());
    gitUncommittedVisible.set(status.uncommittedCount() > 0);
  }

  public void clearGitStatus() {
    gitBranch.set("");
    gitUncommittedCount.set(0);
    gitBranchVisible.set(false);
    gitUncommittedVisible.set(false);
  }

  public ReadOnlyStringProperty auditSummaryProperty() {
    return auditSummary.getReadOnlyProperty();
  }

  public StringProperty auditExportContentProperty() {
    return auditExportContent;
  }

  public void setAuditEvents(List<AuditRepository.AuditEvent> events) {
    Objects.requireNonNull(events, "events are required");
    List<AuditRowView> rows = events.stream().map(this::toAuditRowView).toList();
    auditRows.setAll(rows);
    auditSummary.set("Audit rows: " + auditRows.size());
  }

  public String exportAuditAsCsv() {
    StringBuilder builder = new StringBuilder();
    builder.append(
        "timestamp,os_user,project,environment,connection,operation,changesets_affected,generated_sql,outcome,override_reason,message\n"
    );
    for (AuditRowView row : auditRows) {
      builder.append(csvCell(row.timestamp())).append(',')
          .append(csvCell(row.osUser())).append(',')
          .append(csvCell(row.project())).append(',')
          .append(csvCell(row.environment())).append(',')
          .append(csvCell(row.connection())).append(',')
          .append(csvCell(row.operation())).append(',')
          .append(csvCell(row.changesetsAffected())).append(',')
          .append(csvCell(row.generatedSql())).append(',')
          .append(csvCell(row.outcome())).append(',')
          .append(csvCell(row.overrideReason())).append(',')
          .append(csvCell(row.message()))
          .append('\n');
    }
    String exported = builder.toString();
    auditExportContent.set(exported);
    return exported;
  }

  public String exportAuditAsJson() {
    StringBuilder builder = new StringBuilder();
    builder.append("{\"schemaVersion\":\"v2\",\"exportedAt\":\"")
        .append(ISO_UTC.format(Instant.now()))
        .append("\",\"events\":[");
    for (int index = 0; index < auditRows.size(); index++) {
      AuditRowView row = auditRows.get(index);
      if (index > 0) {
        builder.append(',');
      }
      builder.append('{')
          .append("\"timestamp\":\"").append(escaped(row.timestamp())).append("\",")
          .append("\"osUser\":\"").append(escaped(row.osUser())).append("\",")
          .append("\"project\":\"").append(escaped(row.project())).append("\",")
          .append("\"environment\":\"").append(escaped(row.environment())).append("\",")
          .append("\"connection\":\"").append(escaped(row.connection())).append("\",")
          .append("\"operation\":\"").append(escaped(row.operation())).append("\",")
          .append("\"changesetsAffected\":\"").append(escaped(row.changesetsAffected())).append("\",")
          .append("\"generatedSql\":\"").append(escaped(row.generatedSql())).append("\",")
          .append("\"outcome\":\"").append(escaped(row.outcome())).append("\",")
          .append("\"overrideReason\":\"").append(escaped(row.overrideReason())).append("\",")
          .append("\"message\":\"").append(escaped(row.message())).append("\"")
          .append('}');
    }
    builder.append("]}");
    String exported = builder.toString();
    auditExportContent.set(exported);
    return exported;
  }

  public void setDdlChangelogEntries(List<ChangelogEntryView> entries) {
    ddlChangelogEntries.setAll(Objects.requireNonNull(entries, "entries are required"));
  }

  public void setDmlChangelogEntries(List<ChangelogEntryView> entries) {
    dmlChangelogEntries.setAll(Objects.requireNonNull(entries, "entries are required"));
  }

  public void setDdlChangelogFromNormalized(List<NormalizedChangeset> changesets) {
    Objects.requireNonNull(changesets, "changesets are required");
    setDdlChangelogEntries(changesets.stream()
        .map(value -> new ChangelogEntryView(
            value.executionIndex() + 1,
            value.key().path().toString(),
            value.key().author(),
            value.key().id(),
            String.join(",", value.contexts()),
            String.join(",", value.labels()),
            value.rollbackAvailable() ? "defined" : "none defined",
            value.changeType(),
            value.extensionChangeType()
        ))
        .toList());
  }

  public void setDmlChangelogFromNormalized(List<NormalizedChangeset> changesets) {
    Objects.requireNonNull(changesets, "changesets are required");
    setDmlChangelogEntries(changesets.stream()
        .map(value -> new ChangelogEntryView(
            value.executionIndex() + 1,
            value.key().path().toString(),
            value.key().author(),
            value.key().id(),
            String.join(",", value.contexts()),
            String.join(",", value.labels()),
            value.rollbackAvailable() ? "defined" : "none defined",
            value.changeType(),
            value.extensionChangeType()
        ))
        .toList());
  }

  public void setPromoteTargets(List<String> targets) {
    promoteTargets.setAll(Objects.requireNonNull(targets, "targets are required"));
  }

  public void setPromoteGateRows(List<GateRowView> rows) {
    Objects.requireNonNull(rows, "rows are required");
    promoteGateRows.setAll(rows);
    long blocked = rows.stream().filter(row -> "BLOCKED".equals(row.status())).count();
    long passed = rows.stream().filter(row -> "PASS".equals(row.status())).count();
    promoteSummary.set("Gates: " + rows.size() + " total, " + passed + " pass, " + blocked + " blocked");
  }

  public void setApprovalState(boolean granted, String statusText) {
    approvalGranted.set(granted);
    if (statusText == null || statusText.trim().isEmpty()) {
      approvalStatus.set(granted ? "Approval granted" : "Awaiting approval");
      return;
    }
    approvalStatus.set(statusText.trim());
  }

  public void setSelectedDataFixCount(int count) {
    if (count < 0) {
      throw new IllegalArgumentException("count must be >= 0");
    }
    selectedDataFixCount.set(count);
  }

  public void setRollbackRows(List<RollbackRowView> rows) {
    Objects.requireNonNull(rows, "rows are required");
    rollbackRows.setAll(rows);
    boolean hasUnsupported = rows.stream().anyMatch(row -> !row.rollbackSupported() || !row.rollbackDefined());
    if (hasUnsupported) {
      rollbackHonestyFooter.set("Some rows do not support rollback. Execution is blocked until scope is adjusted.");
    } else {
      rollbackHonestyFooter.set("Rollback coverage verified for selected scope.");
    }
  }

  public void setRollbackMethodPills(List<String> methods) {
    rollbackMethodPills.setAll(Objects.requireNonNull(methods, "methods are required"));
  }

  private MatrixRowView toMatrixRowView(MatrixRow row, List<String> environmentNames) {
    String changesetKey = row.changesetKey().path() + "::" + row.changesetKey().author() + "::" + row.changesetKey().id();
    Map<String, MatrixCellView> cells = new LinkedHashMap<>();
    for (String environmentName : environmentNames) {
      MatrixCell matrixCell = row.cellsByEnvironment().get(environmentName);
      if (matrixCell == null) {
        cells.put(
            environmentName,
            new MatrixCellView(
                "NOT_DEPLOYED",
                "State: NOT_DEPLOYED",
                "DATABASECHANGELOG row unavailable for " + changesetKey
            )
        );
        continue;
      }
      cells.put(
          environmentName,
          new MatrixCellView(
              matrixCell.state(),
              matrixCell.description(),
              "DATABASECHANGELOG key=" + changesetKey + ", detail=" + matrixCell.description()
          )
      );
    }
    return new MatrixRowView(row.executionIndex(), changesetKey, cells);
  }

  private AuditRowView toAuditRowView(AuditRepository.AuditEvent event) {
    String outcome = event.eventType() != null && event.eventType().contains("STARTED")
        ? "PREVIEW"
        : (event.success() ? "SUCCESS" : "FAILED");
    return new AuditRowView(
        ISO_UTC.format(event.occurredAt()),
        nullSafe(event.actor()),
        nullSafe(event.projectName()),
        nullSafe(event.environmentName()),
        nullSafe(event.connectionName()),
        nullSafe(event.operationType()),
        nullSafe(event.changesetsJson()),
        nullSafe(event.generatedSql()),
        outcome,
        nullSafe(event.overrideReason()),
        nullSafe(event.message())
    );
  }

  private static String nullSafe(String value) {
    return value == null ? "" : value;
  }

  private static String csvCell(String value) {
    String normalized = nullSafe(value).replace("\"", "\"\"");
    if (normalized.startsWith("=")
        || normalized.startsWith("+")
        || normalized.startsWith("-")
        || normalized.startsWith("@")) {
      normalized = "'" + normalized;
    }
    return "\"" + normalized + "\"";
  }

  private static String escaped(String value) {
    return nullSafe(value).replace("\\", "\\\\").replace("\"", "\\\"");
  }

  private void rebuildOverviewCards() {
    List<EnvironmentCardView> cards = new ArrayList<>();
    for (int index = 0; index < matrixEnvironmentNames.size(); index++) {
      String environmentName = matrixEnvironmentNames.get(index);
      long knownRows = matrixRows.stream()
          .map(row -> row.cellsByEnvironment().get(environmentName))
          .filter(Objects::nonNull)
          .count();
      long deployedRows = matrixRows.stream()
          .map(row -> row.cellsByEnvironment().get(environmentName))
          .filter(Objects::nonNull)
          .filter(cell -> "DEPLOYED".equals(cell.state()))
          .count();
      cards.add(new EnvironmentCardView(
          environmentName,
          index + 1,
          "jdbc/mongo",
          deployedRows + " of " + knownRows + " changesets deployed",
          "",
          false
      ));
    }
    overviewEnvironmentCards.setAll(cards);
    if (matrixEnvironmentNames.isEmpty()) {
      overviewBreadcrumb.set(OVERVIEW_DEFAULT_BREADCRUMB);
      return;
    }
    overviewBreadcrumb.set(projectName.get() + " > " + String.join(" -> ", matrixEnvironmentNames));
  }

  public record MatrixRowView(
      int executionIndex,
      String changesetKeyDisplay,
      Map<String, MatrixCellView> cellsByEnvironment
  ) {

    public MatrixRowView {
      if (executionIndex < 0) {
        throw new IllegalArgumentException("executionIndex must be >= 0");
      }
      Objects.requireNonNull(changesetKeyDisplay, "changesetKeyDisplay is required");
      cellsByEnvironment = Map.copyOf(Objects.requireNonNull(cellsByEnvironment, "cellsByEnvironment is required"));
    }
  }

  public record EnvironmentCardView(
      String environmentName,
      int rank,
      String endpoint,
      String progressLabel,
      String lastDeploymentTimestamp,
      boolean protectedEnvironment
  ) {

    public EnvironmentCardView {
      environmentName = normalized(environmentName, "environmentName");
      if (rank < 1) {
        throw new IllegalArgumentException("rank must be >= 1");
      }
      endpoint = normalized(endpoint, "endpoint");
      progressLabel = normalized(progressLabel, "progressLabel");
      lastDeploymentTimestamp = normalized(lastDeploymentTimestamp, "lastDeploymentTimestamp");
    }
  }

  public record MatrixCellView(
      String state,
      String description,
      String historyRow
  ) {

    public MatrixCellView {
      state = normalized(state, "state");
      description = normalized(description, "description");
      historyRow = normalized(historyRow, "historyRow");
    }
  }

  public record AuditRowView(
      String timestamp,
      String osUser,
      String project,
      String environment,
      String connection,
      String operation,
      String changesetsAffected,
      String generatedSql,
      String outcome,
      String overrideReason,
      String message
  ) {

    public AuditRowView {
      timestamp = normalized(timestamp, "timestamp");
      osUser = normalized(osUser, "osUser");
      project = normalized(project, "project");
      environment = normalized(environment, "environment");
      connection = normalized(connection, "connection");
      operation = normalized(operation, "operation");
      changesetsAffected = normalized(changesetsAffected, "changesetsAffected");
      generatedSql = normalized(generatedSql, "generatedSql");
      outcome = normalized(outcome, "outcome");
      overrideReason = normalized(overrideReason, "overrideReason");
      message = normalized(message, "message");
    }
  }

  public record ChangelogEntryView(
      int order,
      String sourcePath,
      String author,
      String changesetId,
      String contexts,
      String labels,
      String rollback,
      String changeType,
      boolean extensionChangeType
  ) {

    public ChangelogEntryView(
        int order,
        String sourcePath,
        String author,
        String changesetId,
        String contexts,
        String labels,
        String rollback
    ) {
      this(order, sourcePath, author, changesetId, contexts, labels, rollback, "unknown", false);
    }

    public ChangelogEntryView {
      if (order < 1) {
        throw new IllegalArgumentException("order must be >= 1");
      }
      sourcePath = normalized(sourcePath, "sourcePath");
      author = normalized(author, "author");
      changesetId = normalized(changesetId, "changesetId");
      contexts = normalized(contexts, "contexts");
      labels = normalized(labels, "labels");
      rollback = normalized(rollback, "rollback");
      changeType = normalized(changeType, "changeType");
    }
  }

  public record GateRowView(
      int order,
      String gateName,
      String status,
      String evidence
  ) {

    public GateRowView {
      if (order < 1) {
        throw new IllegalArgumentException("order must be >= 1");
      }
      gateName = normalized(gateName, "gateName");
      status = normalized(status, "status");
      evidence = normalized(evidence, "evidence");
    }
  }

  public record RollbackRowView(
      int order,
      String changeset,
      String rollbackSnippet,
      boolean rollbackDefined,
      boolean rollbackSupported,
      String warning
  ) {

    public RollbackRowView {
      if (order < 1) {
        throw new IllegalArgumentException("order must be >= 1");
      }
      changeset = normalized(changeset, "changeset");
      rollbackSnippet = normalized(rollbackSnippet, "rollbackSnippet");
      warning = normalized(warning, "warning");
    }
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    return value.trim();
  }
}
