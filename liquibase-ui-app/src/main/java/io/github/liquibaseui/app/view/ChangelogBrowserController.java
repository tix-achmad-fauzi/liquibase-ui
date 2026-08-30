package io.github.liquibaseui.app.view;

import javafx.fxml.FXML;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import org.springframework.stereotype.Component;

@Component
public class ChangelogBrowserController {

  @FXML
  private TreeView<String> changelogTreeView;

  @FXML
  public void initialize() {
    TreeItem<String> root = new TreeItem<>("DDL Changelog");
    root.getChildren().add(new TreeItem<>("No changelog loaded"));
    changelogTreeView.setRoot(root);
    changelogTreeView.setShowRoot(true);
    changelogTreeView.setEditable(false);
    changelogTreeView.setFocusTraversable(true);
  }
}
