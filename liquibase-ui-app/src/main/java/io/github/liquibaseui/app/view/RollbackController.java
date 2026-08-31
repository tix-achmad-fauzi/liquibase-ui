package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.RollbackRowView;
import java.util.List;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Label;
import org.springframework.stereotype.Component;

@Component
public class RollbackController {

  private final ProjectStateViewModel stateViewModel;
  private final DirtyTreeConfirmationService dirtyTreeConfirmationService;

  @FXML
  private ListView<String> rollbackMethodListView;
  @FXML
  private ListView<RollbackRowView> rollbackRowsListView;
  @FXML
  private Label rollbackHonestyFooterLabel;
  @FXML
  private Button executeRollbackButton;

  public RollbackController(
      ProjectStateViewModel stateViewModel,
      DirtyTreeConfirmationService dirtyTreeConfirmationService
  ) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
    this.dirtyTreeConfirmationService =
        Objects.requireNonNull(dirtyTreeConfirmationService, "dirtyTreeConfirmationService is required");
  }

  @FXML
  public void initialize() {
    if (stateViewModel.rollbackRows().isEmpty()) {
      stateViewModel.setRollbackRows(List.of(
          new RollbackRowView(1, "changelog.yaml::demo::001", "rollback to previous", true, true, ""),
          new RollbackRowView(2, "changelog.yaml::demo::002", "", false, false, "rollback is undefined")
      ));
    }

    rollbackMethodListView.setItems(stateViewModel.rollbackMethodPills());
    rollbackRowsListView.setItems(stateViewModel.rollbackRows());
    rollbackRowsListView.setCellFactory(list -> new RollbackRowCell());
    rollbackHonestyFooterLabel.textProperty().bind(stateViewModel.rollbackHonestyFooterProperty());
    executeRollbackButton.disableProperty().bind(stateViewModel.rollbackExecuteEnabledProperty().not());
  }

  @FXML
  public void openPreview() {
    stateViewModel.markPreviewOpened();
  }

  @FXML
  public void executeRollbackAction() {
    if (!dirtyTreeConfirmationService.confirmBeforeExecute()) {
      return;
    }
    stateViewModel.setStatus("Executing rollback");
  }

  private static final class RollbackRowCell extends ListCell<RollbackRowView> {
    @Override
    protected void updateItem(RollbackRowView item, boolean empty) {
      super.updateItem(item, empty);
      if (empty || item == null) {
        setText(null);
        getStyleClass().removeAll("rollback-row-cell", "rollback-row-warning");
        return;
      }
      if (!getStyleClass().contains("rollback-row-cell")) {
        getStyleClass().add("rollback-row-cell");
      }
      boolean warning = !item.rollbackDefined() || !item.rollbackSupported();
      getStyleClass().remove("rollback-row-warning");
      if (warning) {
        getStyleClass().add("rollback-row-warning");
      }
      String marker = warning ? "none defined" : "defined";
      setText("#" + item.order()
          + " " + item.changeset()
          + " | rollback: " + marker
          + " | snippet: " + item.rollbackSnippet()
          + (item.warning().isBlank() ? "" : " | warning: " + item.warning()));
    }
  }
}
