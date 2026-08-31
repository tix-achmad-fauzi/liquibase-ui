package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.GateRowView;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.operation.PromotionGateResult;
import io.github.liquibaseui.core.port.ApprovalPolicy;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import org.springframework.stereotype.Component;

@Component
public class PromoteDdlController {

  private final ProjectStateViewModel stateViewModel;
  private final DirtyTreeConfirmationService dirtyTreeConfirmationService;

  @FXML
  private Label protectedBannerLabel;
  @FXML
  private ListView<String> targetListView;
  @FXML
  private ListView<GateRowView> gateListView;
  @FXML
  private Label gateSummaryLabel;
  @FXML
  private Label approvalStatusLabel;
  @FXML
  private Button executeButton;

  public PromoteDdlController(
      ProjectStateViewModel stateViewModel,
      DirtyTreeConfirmationService dirtyTreeConfirmationService
  ) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
    this.dirtyTreeConfirmationService =
        Objects.requireNonNull(dirtyTreeConfirmationService, "dirtyTreeConfirmationService is required");
  }

  @FXML
  public void initialize() {
    protectedBannerLabel.visibleProperty().bind(stateViewModel.protectedEnvironmentProperty());
    protectedBannerLabel.managedProperty().bind(protectedBannerLabel.visibleProperty());

    if (stateViewModel.promoteTargets().isEmpty()) {
      stateViewModel.setPromoteTargets(List.of("dev", "staging", "production"));
    }
    if (stateViewModel.promoteGateRows().isEmpty()) {
      stateViewModel.setPromoteGateRows(List.of(
          new GateRowView(1, "Predecessor continuity", "PASS", "No gaps"),
          new GateRowView(2, "Checksum drift", "PASS", "No drift detected"),
          new GateRowView(3, "Target checksum drift", "PASS", "Target clean")
      ));
    }

    targetListView.setItems(stateViewModel.promoteTargets());
    gateListView.setItems(stateViewModel.promoteGateRows());
    gateListView.setCellFactory(list -> new GateRowCell());
    gateSummaryLabel.textProperty().bind(stateViewModel.promoteSummaryProperty());
    approvalStatusLabel.textProperty().bind(stateViewModel.approvalStatusProperty());
    executeButton.disableProperty().bind(stateViewModel.executionEnabledProperty().not());
  }

  @FXML
  public void openPreview() {
    stateViewModel.markPreviewOpened();
  }

  @FXML
  public void executePromoteAction() {
    if (!dirtyTreeConfirmationService.confirmBeforeExecute()) {
      return;
    }
    stateViewModel.setStatus("Executing promote DDL");
  }

  public void setGateResult(PromotionGateResult result) {
    Objects.requireNonNull(result, "result is required");
    stateViewModel.setPromoteGateRows(toRows(result.evidence()));
  }

  public void setApprovalDecision(ApprovalPolicy.ApprovalDecision decision) {
    Objects.requireNonNull(decision, "decision is required");
    stateViewModel.setApprovalState(decision.approved(), decision.reason());
  }

  private static List<GateRowView> toRows(Map<ChangesetKey, String> evidence) {
    if (evidence.isEmpty()) {
      return List.of(new GateRowView(1, "Promotion gate", "PASS", "No blocking evidence"));
    }
    int order = 1;
    java.util.ArrayList<GateRowView> rows = new java.util.ArrayList<>();
    for (Map.Entry<ChangesetKey, String> entry : evidence.entrySet()) {
      String status = entry.getValue().toLowerCase().contains("missing")
          || entry.getValue().toLowerCase().contains("mismatch")
          || entry.getValue().toLowerCase().contains("drift")
          ? "BLOCKED"
          : "PASS";
      String gateName = entry.getKey().path() + "::" + entry.getKey().author() + "::" + entry.getKey().id();
      rows.add(new GateRowView(order++, gateName, status, entry.getValue()));
    }
    return rows;
  }

  private static final class GateRowCell extends ListCell<GateRowView> {
    @Override
    protected void updateItem(GateRowView item, boolean empty) {
      super.updateItem(item, empty);
      if (empty || item == null) {
        setText(null);
        getStyleClass().removeAll("promote-gate-cell", "promote-gate-pass", "promote-gate-blocked");
        return;
      }
      if (!getStyleClass().contains("promote-gate-cell")) {
        getStyleClass().add("promote-gate-cell");
      }
      getStyleClass().removeAll("promote-gate-pass", "promote-gate-blocked");
      getStyleClass().add("PASS".equals(item.status()) ? "promote-gate-pass" : "promote-gate-blocked");
      setText("#" + item.order() + " " + item.gateName() + " | " + item.status() + " | " + item.evidence());
    }
  }
}
