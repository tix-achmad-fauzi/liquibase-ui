package io.github.liquibaseui.app.navigation;

import io.github.liquibaseui.app.navigation.NavigationStructure.Destination;
import io.github.liquibaseui.app.navigation.NavigationStructure.Section;
import io.github.liquibaseui.app.service.StartupStateService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import java.util.EnumMap;
import java.util.Map;
import java.util.ResourceBundle;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.springframework.stereotype.Component;

@Component
public class NavigationShell extends BorderPane {

  private final ProjectStateViewModel stateViewModel;
  private final FxmlViewLoader fxmlViewLoader;
  private final StartupStateService startupStateService;
  private final ResourceBundle messages;
  private final StringProperty currentBranch = new SimpleStringProperty("master");
  private final Map<Destination, Button> destinationButtons = new EnumMap<>(Destination.class);
  private final Map<Destination, Node> destinationContent = new EnumMap<>(Destination.class);
  private final PageHeader pageHeader = new PageHeader();
  private final StackPane contentPane = new StackPane();

  public NavigationShell(
      ProjectStateViewModel stateViewModel,
      FxmlViewLoader fxmlViewLoader,
      StartupStateService startupStateService,
      ResourceBundle messages
  ) {
    this.stateViewModel = stateViewModel;
    this.fxmlViewLoader = fxmlViewLoader;
    this.startupStateService = startupStateService;
    this.messages = messages;
    getStyleClass().add("app-shell");
    setPadding(new Insets(0));
    setLeft(buildSidebar());
    setCenter(buildMainArea());
    pageHeader.logicalDatabaseSelector().getItems().setAll("orders", "billing");
    pageHeader.setLogicalDatabaseLabel(messages.getString("shell.logicalDatabase"));
    pageHeader.setProjectOpen(startupStateService.projectOpenProperty().get());
    startupStateService.projectOpenProperty().addListener((observable, wasOpen, isOpen) -> pageHeader.setProjectOpen(isOpen));
    startupStateService.destinationProperty().addListener((observable, previous, next) -> activate(next));
    activate(startupStateService.currentDestination());
  }

  public void showProjectStartView() {
    startupStateService.markProjectClosed();
  }

  public void showEnvironmentManagementView() {
    activate(Destination.CONNECTIONS);
  }

  public void showMatrixView() {
    activate(Destination.OVERVIEW);
  }

  public void showAuditLogView() {
    activate(Destination.AUDIT_LOG);
  }

  public void showPreviewView() {
    activate(Destination.PROMOTE_DDL);
  }

  private Node buildSidebar() {
    Label productLabel = new Label(messages.getString("shell.productName"));
    productLabel.getStyleClass().add("sidebar-product-title");

    Label subtitleLabel = new Label(messages.getString("shell.subtitle"));
    subtitleLabel.getStyleClass().add("sidebar-product-subtitle");

    SidebarProjectCard projectCard = new SidebarProjectCard(
        stateViewModel,
        currentBranch,
        startupStateService.projectOpenProperty(),
        messages
    );

    VBox sections = new VBox(12);
    for (Section section : NavigationStructure.sections()) {
      Label sectionLabel = new Label(section.label());
      sectionLabel.getStyleClass().add("sidebar-section-title");
      VBox sectionItems = new VBox(4);
      for (Destination destination : section.destinations()) {
        sectionItems.getChildren().add(createDestinationButton(destination));
      }
      sections.getChildren().addAll(sectionLabel, sectionItems);
    }

    Label vaultStatusDot = new Label("●");
    vaultStatusDot.getStyleClass().add("vault-status-dot");
    Label vaultStatusText = new Label();
    vaultStatusText.textProperty().bind(
        Bindings.when(stateViewModel.statusProperty().isEqualTo("Vault locked"))
            .then(messages.getString("shell.vaultLocked"))
            .otherwise(messages.getString("shell.vaultUnlocked"))
    );
    vaultStatusText.getStyleClass().add("vault-status-text");
    HBox vaultFooter = new HBox(6, vaultStatusDot, vaultStatusText);
    vaultFooter.getStyleClass().add("sidebar-vault-footer");
    vaultFooter.setAlignment(Pos.CENTER_LEFT);

    VBox top = new VBox(12, productLabel, subtitleLabel, projectCard, sections);
    VBox.setVgrow(sections, Priority.ALWAYS);
    VBox sidebar = new VBox(16, top, vaultFooter);
    sidebar.getStyleClass().add("app-sidebar");
    sidebar.setPadding(new Insets(16));
    return sidebar;
  }

  private Node buildMainArea() {
    contentPane.getStyleClass().add("page-content");

    BorderPane mainArea = new BorderPane();
    mainArea.getStyleClass().add("main-area");
    mainArea.setPadding(new Insets(16));
    mainArea.setTop(pageHeader);
    mainArea.setCenter(contentPane);
    return mainArea;
  }

  private Button createDestinationButton(Destination destination) {
    Label textLabel = new Label(destination.title());
    textLabel.getStyleClass().add("nav-item-text");
    Label badgeLabel = new Label(defaultBadge(destination));
    badgeLabel.getStyleClass().addAll("nav-item-badge", badgeClass(destination));
    badgeLabel.managedProperty().bind(badgeLabel.visibleProperty());
    badgeLabel.setVisible(!badgeLabel.getText().isBlank());

    HBox row = new HBox(8, textLabel, badgeLabel);
    row.setAlignment(Pos.CENTER_LEFT);
    HBox.setHgrow(textLabel, Priority.ALWAYS);

    Button button = new Button();
    button.getStyleClass().add("nav-item");
    button.setMaxWidth(Double.MAX_VALUE);
    button.setGraphic(row);
    button.setFocusTraversable(true);
    button.setAccessibleText(destination.title() + " navigation item");
    button.setOnAction(event -> activate(destination));
    destinationButtons.put(destination, button);
    return button;
  }

  private void activate(Destination destination) {
    for (Map.Entry<Destination, Button> entry : destinationButtons.entrySet()) {
      Button button = entry.getValue();
      if (entry.getKey() == destination) {
        if (!button.getStyleClass().contains("nav-item-active")) {
          button.getStyleClass().add("nav-item-active");
        }
      } else {
        button.getStyleClass().remove("nav-item-active");
      }
    }
    pageHeader.setTitle(destination.title());
    pageHeader.setSubtitle(destination.subtitle());
    try {
      Node content = destinationContent.computeIfAbsent(destination, this::loadDestinationContent);
      contentPane.getChildren().setAll(content);
    } catch (RuntimeException exception) {
      Label errorLabel = new Label("Failed to load view: " + destination.title());
      errorLabel.getStyleClass().add("page-placeholder");
      contentPane.getChildren().setAll(errorLabel);
    }
  }

  private static String defaultBadge(Destination destination) {
    return switch (destination) {
      case PROMOTE_DDL -> "! gate 0";
      case CONNECTIONS, LOCKS, DRIVERS -> "! warn 0";
      default -> "";
    };
  }

  private static String badgeClass(Destination destination) {
    return switch (destination) {
      case PROMOTE_DDL -> "nav-item-badge-promote";
      case CONNECTIONS, LOCKS, DRIVERS -> "nav-item-badge-warning";
      default -> "nav-item-badge-default";
    };
  }

  private Node loadDestinationContent(Destination destination) {
    return fxmlViewLoader.load(destinationFileName(destination));
  }

  private static String destinationFileName(Destination destination) {
    return switch (destination) {
      case OVERVIEW -> "overview-view.fxml";
      case CHANGELOGS -> "changelogs-view.fxml";
      case PROMOTE_DDL -> "promote-ddl-view.fxml";
      case DATA_FIXES -> "data-fixes-view.fxml";
      case ROLLBACK -> "rollback-view.fxml";
      case CONNECTIONS -> "connections-view.fxml";
      case LOCKS -> "locks-view.fxml";
      case DRIVERS -> "drivers-view.fxml";
      case AUDIT_LOG -> "audit-log-view.fxml";
      case FIRST_LAUNCH -> "first-launch-view.fxml";
    };
  }
}
