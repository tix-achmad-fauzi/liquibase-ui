package io.github.liquibaseui.app.navigation;

import io.github.liquibaseui.app.navigation.NavigationStructure.Destination;
import io.github.liquibaseui.app.navigation.NavigationStructure.NavDestination;
import io.github.liquibaseui.app.navigation.NavigationStructure.Section;
import io.github.liquibaseui.app.service.StartupStateService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.engine.git.JGitGitStatusAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import javafx.beans.binding.Bindings;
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
  private final GitStatusPort gitStatusPort = new JGitGitStatusAdapter();
  private final Map<Destination, Button> destinationButtons = new EnumMap<>(Destination.class);
  private final Map<Destination, Node> destinationContent = new EnumMap<>(Destination.class);
  private final Map<Destination, NavDestination> destinationRegistry = new EnumMap<>(Destination.class);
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
    NavigationStructure.destinations().forEach(destination -> destinationRegistry.put(destination.destination(), destination));
    getStyleClass().add("app-shell");
    setPadding(new Insets(0));
    setLeft(buildSidebar());
    setCenter(buildMainArea());
    pageHeader.logicalDatabaseSelector().getItems().setAll("orders", "billing");
    pageHeader.setLogicalDatabaseLabel(messages.getString("shell.logicalDatabase"));
    pageHeader.setSchemaToolsLabel(messages.getString("tools.schemaDiffAction"));
    pageHeader.setSchemaToolsAction(this::openSchemaToolsView);
    pageHeader.setProjectOpen(startupStateService.projectOpenProperty().get());
    startupStateService.projectOpenProperty().addListener((observable, wasOpen, isOpen) -> {
      pageHeader.setProjectOpen(isOpen);
      refreshGitStatus();
    });
    startupStateService.destinationProperty().addListener((observable, previous, next) -> activate(next));
    activate(startupStateService.currentDestination());
    refreshGitStatus();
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
        startupStateService.projectOpenProperty(),
        messages
    );

    VBox sections = new VBox(12);
    for (Section section : NavigationStructure.sections()) {
      Label sectionLabel = new Label(messages.getString(section.group().labelKey()));
      sectionLabel.getStyleClass().add("sidebar-section-title");
      VBox sectionItems = new VBox(4);
      for (NavDestination destination : section.destinations()) {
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

  private Button createDestinationButton(NavDestination destination) {
    String title = messages.getString(destination.labelKey());
    Label textLabel = new Label(title);
    textLabel.getStyleClass().add("nav-item-text");
    Label badgeLabel = new Label(destination.badgeBinding());
    badgeLabel.getStyleClass().addAll("nav-item-badge", destination.badgeStyleClass());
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
    button.setAccessibleText(title + " navigation item");
    button.setOnAction(event -> activate(destination.destination()));
    destinationButtons.put(destination.destination(), button);
    return button;
  }

  private void activate(Destination destination) {
    NavDestination destinationSpec = destinationSpec(destination);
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
    pageHeader.setTitle(messages.getString(destinationSpec.labelKey()));
    pageHeader.setSubtitle(destinationSpec.subtitle());
    refreshGitStatus();
    try {
      Node content = destinationContent.computeIfAbsent(destination, this::loadDestinationContent);
      contentPane.getChildren().setAll(content);
    } catch (RuntimeException exception) {
      Label errorLabel = new Label("Failed to load view: " + messages.getString(destinationSpec.labelKey()));
      errorLabel.getStyleClass().add("page-placeholder");
      contentPane.getChildren().setAll(errorLabel);
    }
  }

  private Node loadDestinationContent(Destination destination) {
    return fxmlViewLoader.load(destinationSpec(destination).fxmlPath());
  }

  private void openSchemaToolsView() {
    pageHeader.setTitle(messages.getString("tools.schemaDiffTitle"));
    pageHeader.setSubtitle(messages.getString("tools.schemaDiffSubtitle"));
    contentPane.getChildren().setAll(fxmlViewLoader.load("schema-diff-view.fxml"));
  }

  private void refreshGitStatus() {
    if (!startupStateService.projectOpenProperty().get()) {
      stateViewModel.clearGitStatus();
      return;
    }

    Path projectRoot = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
    List<Path> scopedPaths = resolveDefaultScopedPaths(projectRoot);
    stateViewModel.setGitStatus(gitStatusPort.status(projectRoot, scopedPaths));
  }

  private static List<Path> resolveDefaultScopedPaths(Path projectRoot) {
    Path dbRoot = projectRoot.resolve("db");
    if (Files.isDirectory(dbRoot)) {
      return List.of(dbRoot);
    }
    return List.of();
  }

  private NavDestination destinationSpec(Destination destination) {
    NavDestination specification = destinationRegistry.get(destination);
    if (specification == null) {
      throw new IllegalArgumentException("Unknown destination: " + destination);
    }
    return specification;
  }
}
