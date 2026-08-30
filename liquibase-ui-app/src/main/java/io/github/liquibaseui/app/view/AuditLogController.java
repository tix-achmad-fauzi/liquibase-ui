package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.AuditRowView;
import io.github.liquibaseui.core.port.AuditRepository;
import java.util.List;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import org.springframework.stereotype.Component;

@Component
public class AuditLogController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private ListView<AuditRowView> auditListView;
  @FXML
  private Label auditSummaryLabel;
  @FXML
  private TextArea selectedAuditDetailTextArea;
  @FXML
  private TextArea exportOutputTextArea;

  public AuditLogController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    auditListView.setItems(stateViewModel.auditRows());
    auditListView.setCellFactory(list -> new AuditSummaryCell());
    auditSummaryLabel.textProperty().bind(stateViewModel.auditSummaryProperty());
    exportOutputTextArea.textProperty().bindBidirectional(stateViewModel.auditExportContentProperty());
    auditListView.getSelectionModel().selectedItemProperty().addListener((obs, oldValue, newValue) -> {
      if (newValue == null) {
        selectedAuditDetailTextArea.setText("");
        return;
      }
      selectedAuditDetailTextArea.setText(
          "timestamp=" + newValue.timestamp() + "\n"
              + "user=" + newValue.osUser() + "\n"
              + "project=" + newValue.project() + "\n"
              + "environment=" + newValue.environment() + "\n"
              + "connection=" + newValue.connection() + "\n"
              + "operation=" + newValue.operation() + "\n"
              + "changesets=" + newValue.changesetsAffected() + "\n"
              + "generatedSql=" + newValue.generatedSql() + "\n"
              + "outcome=" + newValue.outcome() + "\n"
              + "overrideReason=" + newValue.overrideReason() + "\n"
              + "message=" + newValue.message()
      );
    });
  }

  public void setAuditEvents(List<AuditRepository.AuditEvent> events) {
    stateViewModel.setAuditEvents(events);
  }

  @FXML
  public void exportCsv() {
    stateViewModel.exportAuditAsCsv();
  }

  @FXML
  public void exportJson() {
    stateViewModel.exportAuditAsJson();
  }

  private static final class AuditSummaryCell extends ListCell<AuditRowView> {
    @Override
    protected void updateItem(AuditRowView item, boolean empty) {
      super.updateItem(item, empty);
      if (empty || item == null) {
        setText(null);
        getStyleClass().removeAll("audit-summary-cell", "audit-outcome-preview", "audit-outcome-success", "audit-outcome-failed");
        return;
      }
      if (!getStyleClass().contains("audit-summary-cell")) {
        getStyleClass().add("audit-summary-cell");
      }
      getStyleClass().removeAll("audit-outcome-preview", "audit-outcome-success", "audit-outcome-failed");
      String outcomeClass = switch (item.outcome()) {
        case "PREVIEW" -> "audit-outcome-preview";
        case "SUCCESS" -> "audit-outcome-success";
        default -> "audit-outcome-failed";
      };
      getStyleClass().add(outcomeClass);
      setText(item.timestamp() + " | " + item.operation() + " | " + item.connection() + " | " + item.outcome());
    }
  }
}
