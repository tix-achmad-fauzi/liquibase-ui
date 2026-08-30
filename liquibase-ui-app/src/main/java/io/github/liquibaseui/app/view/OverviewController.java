package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.EnvironmentCardView;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.MatrixCellView;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.MatrixRowView;
import java.util.List;
import java.util.Objects;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import org.springframework.stereotype.Component;

@Component
public class OverviewController {

  private static final List<String> MATRIX_STATE_STYLE_CLASSES = List.of(
      "matrix-state-not-deployed",
      "matrix-state-pending",
      "matrix-state-deployed",
      "matrix-state-failed",
      "matrix-state-checksum-drift",
      "matrix-state-blocked-by-gate",
      "matrix-state-unavailable"
  );

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private Label breadcrumbLabel;
  @FXML
  private ListView<EnvironmentCardView> environmentCardListView;
  @FXML
  private TableView<MatrixRowView> matrixTableView;
  @FXML
  private Label cellDetailLabel;
  @FXML
  private FlowPane legendFlowPane;

  public OverviewController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    breadcrumbLabel.textProperty().bind(stateViewModel.overviewBreadcrumbProperty());
    environmentCardListView.setItems(stateViewModel.overviewEnvironmentCards());
    environmentCardListView.setCellFactory(listView -> new EnvironmentCardCell());

    matrixTableView.setItems(stateViewModel.matrixRows());
    matrixTableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    matrixTableView.getSelectionModel().setCellSelectionEnabled(true);
    configureFixedColumns();
    rebuildEnvironmentColumns();
    stateViewModel.matrixEnvironmentNames().addListener((ListChangeListener<String>) change -> rebuildEnvironmentColumns());
    cellDetailLabel.textProperty().bind(stateViewModel.selectedMatrixCellDetailProperty());

    stateViewModel.overviewLegendItems().forEach(item -> {
      Label chip = new Label(item);
      chip.getStyleClass().addAll("overview-legend-chip", "overview-legend-" + item.toLowerCase().replace(' ', '-'));
      legendFlowPane.getChildren().add(chip);
    });
  }

  @FXML
  public void refreshStatus() {
    stateViewModel.setStatus("Refreshing overview...");
  }

  private void configureFixedColumns() {
    TableColumn<MatrixRowView, Number> indexColumn = new TableColumn<>("Order");
    indexColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().executionIndex()));
    indexColumn.setSortable(false);
    indexColumn.setPrefWidth(90);

    TableColumn<MatrixRowView, String> keyColumn = new TableColumn<>("Changeset");
    keyColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().changesetKeyDisplay()));
    keyColumn.setSortable(false);
    keyColumn.setPrefWidth(320);

    TableColumn<MatrixRowView, String> rollbackColumn = new TableColumn<>("Rollback");
    rollbackColumn.setCellValueFactory(data -> {
      MatrixRowView row = data.getValue();
      String marker = row.changesetKeyDisplay().contains("rollback") ? "defined" : "none defined";
      return new ReadOnlyStringWrapper(marker);
    });
    rollbackColumn.setSortable(false);
    rollbackColumn.setPrefWidth(140);

    matrixTableView.getColumns().setAll(indexColumn, keyColumn, rollbackColumn);
  }

  private void rebuildEnvironmentColumns() {
    if (matrixTableView.getColumns().size() > 3) {
      matrixTableView.getColumns().remove(3, matrixTableView.getColumns().size());
    }
    for (String environmentName : stateViewModel.matrixEnvironmentNames()) {
      TableColumn<MatrixRowView, MatrixCellView> environmentColumn = new TableColumn<>(environmentName);
      environmentColumn.setCellValueFactory(data -> {
        MatrixCellView cell = data.getValue().cellsByEnvironment().get(environmentName);
        if (cell == null) {
          return new ReadOnlyObjectWrapper<>(new MatrixCellView(
              "NOT_DEPLOYED",
              "State: NOT_DEPLOYED",
              "DATABASECHANGELOG row unavailable"
          ));
        }
        return new ReadOnlyObjectWrapper<>(cell);
      });
      environmentColumn.setCellFactory(column -> buildStateCell(environmentName));
      environmentColumn.setSortable(false);
      environmentColumn.setPrefWidth(190);
      matrixTableView.getColumns().add(environmentColumn);
    }
  }

  private TableCell<MatrixRowView, MatrixCellView> buildStateCell(String environmentName) {
    return new TableCell<>() {
      @Override
      protected void updateItem(MatrixCellView item, boolean empty) {
        super.updateItem(item, empty);
        getStyleClass().removeAll(MATRIX_STATE_STYLE_CLASSES);
        if (empty || item == null) {
          setText(null);
          setAccessibleText(null);
          setOnMouseClicked(null);
          return;
        }
        setText(item.state());
        setAccessibleText(item.state() + " " + item.historyRow());
        String styleClass = "matrix-state-" + item.state().toLowerCase().replace('_', '-');
        getStyleClass().add(styleClass);
        setOnMouseClicked(event -> {
          MatrixRowView row = getTableRow() == null ? null : getTableRow().getItem();
          if (row != null) {
            stateViewModel.selectMatrixCell(row, environmentName);
          }
        });
      }
    };
  }

  private static final class EnvironmentCardCell extends ListCell<EnvironmentCardView> {
    @Override
    protected void updateItem(EnvironmentCardView item, boolean empty) {
      super.updateItem(item, empty);
      if (empty || item == null) {
        setText(null);
        getStyleClass().remove("overview-card-cell");
        return;
      }
      if (!getStyleClass().contains("overview-card-cell")) {
        getStyleClass().add("overview-card-cell");
      }
      String protectedLabel = item.protectedEnvironment() ? "Protected" : "";
      String details = item.environmentName()
          + " (rank " + item.rank() + ")"
          + " | " + item.endpoint()
          + " | " + item.progressLabel()
          + (protectedLabel.isEmpty() ? "" : " | " + protectedLabel);
      setText(details);
    }
  }
}
