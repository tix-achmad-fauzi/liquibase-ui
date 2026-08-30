package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.MatrixCellView;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel.MatrixRowView;
import java.util.List;
import java.util.Objects;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import org.springframework.stereotype.Component;

@Component
public class CrossEnvironmentMatrixController {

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
  private TableView<MatrixRowView> matrixTableView;
  @FXML
  private Label matrixSummaryLabel;
  @FXML
  private Label cellDetailLabel;

  public CrossEnvironmentMatrixController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    matrixTableView.setItems(stateViewModel.matrixRows());
    matrixTableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    matrixTableView.getSelectionModel().setCellSelectionEnabled(true);

    configureFixedColumns();
    rebuildEnvironmentColumns();

    stateViewModel.matrixEnvironmentNames().addListener((ListChangeListener<String>) change -> rebuildEnvironmentColumns());
    matrixSummaryLabel.textProperty().bind(stateViewModel.matrixSummaryProperty());
    cellDetailLabel.textProperty().bind(stateViewModel.selectedMatrixCellDetailProperty());
  }

  public void setMatrixRows(List<MatrixRowView> rows, List<String> environments) {
    stateViewModel.setMatrixRows(rows, environments);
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

    matrixTableView.getColumns().setAll(indexColumn, keyColumn);
  }

  private void rebuildEnvironmentColumns() {
    if (matrixTableView.getColumns().size() > 2) {
      matrixTableView.getColumns().remove(2, matrixTableView.getColumns().size());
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
        setText(asStateLabel(item.state()));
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

  private static String asStateLabel(String state) {
    return switch (state) {
      case "CHECKSUM_DRIFT" -> "[DRIFT] CHECKSUM_DRIFT";
      case "DEPLOYED" -> "[OK] DEPLOYED";
      case "BLOCKED_BY_GATE" -> "[BLOCKED] BLOCKED_BY_GATE";
      case "FAILED" -> "[FAILED] FAILED";
      case "PENDING" -> "[PENDING] PENDING";
      case "NOT_DEPLOYED" -> "[NONE] NOT_DEPLOYED";
      case "UNAVAILABLE" -> "[UNAVAILABLE] UNAVAILABLE";
      default -> "[STATE] " + state;
    };
  }
}
