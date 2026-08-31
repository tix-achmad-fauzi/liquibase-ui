package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.ChangelogEntryView;
import java.util.List;
import java.util.Objects;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import org.springframework.stereotype.Component;

@Component
public class DataFixesController {

  private final ProjectStateViewModel stateViewModel;
  private final DirtyTreeConfirmationService dirtyTreeConfirmationService;

  @FXML
  private Label protectedBannerLabel;
  @FXML
  private ListView<ChangelogEntryView> dmlChangesetListView;
  @FXML
  private Button runButton;

  public DataFixesController(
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

    if (stateViewModel.dmlChangelogEntries().isEmpty()) {
      stateViewModel.setDmlChangelogEntries(List.of(
          new ChangelogEntryView(1, "db/orders/dml/changelog.yaml", "demo", "seed-1", "", "seed", "none defined"),
          new ChangelogEntryView(2, "db/orders/dml/changelog.yaml", "demo", "seed-2", "", "patch", "defined")
      ));
    }

    dmlChangesetListView.setItems(stateViewModel.dmlChangelogEntries());
    dmlChangesetListView.setCellFactory(list -> new DmlEntryCell());
    dmlChangesetListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
    dmlChangesetListView.getSelectionModel().getSelectedItems()
        .addListener((ListChangeListener<ChangelogEntryView>) change ->
            stateViewModel.setSelectedDataFixCount(dmlChangesetListView.getSelectionModel().getSelectedItems().size()));

    runButton.textProperty().bind(stateViewModel.dataFixRunLabelProperty());
    runButton.disableProperty().bind(stateViewModel.dataFixRunEnabledProperty().not());
  }

  @FXML
  public void openPreview() {
    stateViewModel.markPreviewOpened();
  }

  @FXML
  public void runAction() {
    if (!dirtyTreeConfirmationService.confirmBeforeExecute()) {
      return;
    }
    stateViewModel.setStatus("Executing data fixes");
  }

  private static final class DmlEntryCell extends ListCell<ChangelogEntryView> {
    @Override
    protected void updateItem(ChangelogEntryView item, boolean empty) {
      super.updateItem(item, empty);
      if (empty || item == null) {
        setText(null);
        return;
      }
      setText("#" + item.order()
          + " " + item.sourcePath()
          + " :: " + item.changesetId()
          + " | labels: " + item.labels());
    }
  }
}
