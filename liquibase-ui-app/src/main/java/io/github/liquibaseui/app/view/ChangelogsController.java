package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.ChangelogEntryView;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import org.springframework.stereotype.Component;

@Component
public class ChangelogsController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private Label ddlCardSubtitle;
  @FXML
  private Label dmlCardSubtitle;
  @FXML
  private ListView<ChangelogEntryView> ddlListView;
  @FXML
  private ListView<ChangelogEntryView> dmlListView;

  public ChangelogsController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    ddlCardSubtitle.setText("Tracked in DATABASECHANGELOG, ordered by include/includeAll");
    dmlCardSubtitle.setText("Tracked in DATABASECHANGELOG_DML, ordered by include/includeAll");

    ddlListView.setItems(stateViewModel.ddlChangelogEntries());
    dmlListView.setItems(stateViewModel.dmlChangelogEntries());
    ddlListView.setCellFactory(list -> new ChangelogEntryCell());
    dmlListView.setCellFactory(list -> new ChangelogEntryCell());
  }

  private static final class ChangelogEntryCell extends ListCell<ChangelogEntryView> {
    @Override
    protected void updateItem(ChangelogEntryView item, boolean empty) {
      super.updateItem(item, empty);
      if (empty || item == null) {
        setText(null);
        getStyleClass().remove("changelog-entry-cell");
        return;
      }
      if (!getStyleClass().contains("changelog-entry-cell")) {
        getStyleClass().add("changelog-entry-cell");
      }
      String extensionBadge = item.extensionChangeType() ? " | badge: extension" : "";
      setText("#" + item.order()
          + " " + item.sourcePath()
          + " :: " + item.author()
          + "::" + item.changesetId()
          + " | type: " + item.changeType()
          + " | rollback: " + item.rollback()
          + " | contexts: " + item.contexts()
          + " | labels: " + item.labels()
          + extensionBadge);
    }
  }
}
