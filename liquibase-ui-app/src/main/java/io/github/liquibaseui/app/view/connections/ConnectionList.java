package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.port.ConnectionTester.ConnectionTestResult;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Master list of the Connections screen (mockup 6), a panel headed "N connections": one row per
 * connection with its name, an engine and environment caption, and a pill with the outcome of the last
 * test in this view (OK or the error code).
 */
class ConnectionList extends Composite<Panel> {

  private final Grid<DatabaseConnection> grid = new Grid<>();
  private final Map<ConnectionId, ConnectionTestResult> lastTests = new HashMap<>();
  private Map<EnvironmentId, String> environmentNames = Map.of();

  ConnectionList(Consumer<Optional<DatabaseConnection>> onSelect) {
    Panel panel = getContent();
    panel.setId("connection-list");
    grid.setId("connection-grid");
    grid.addClassName("lbui-table");
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("connections.list.empty"));
    grid.addColumn(new ComponentRenderer<>(this::row)).setKey("connection");
    grid.addSelectionListener(event -> onSelect.accept(event.getFirstSelectedItem()));
    panel.add(grid);
  }

  void show(List<DatabaseConnection> connections, List<Environment> environments) {
    environmentNames = environments.stream().collect(Collectors.toMap(Environment::id, Environment::name));
    getContent().setTitle(getTranslation("connections.list.count", connections.size()));
    grid.setItems(connections);
  }

  void select(ConnectionId id) {
    grid.getListDataView().getItems()
        .filter(connection -> connection.id().equals(id))
        .findFirst()
        .ifPresentOrElse(grid::select, grid::deselectAll);
  }

  void deselect() {
    grid.deselectAll();
  }

  void recordTest(ConnectionId id, ConnectionTestResult result) {
    lastTests.put(id, result);
    grid.getDataProvider().refreshAll();
  }

  Grid<DatabaseConnection> grid() {
    return grid;
  }

  private Div row(DatabaseConnection connection) {
    Span name = new Span(connection.name());
    name.addClassName("lbui-connection-name");
    Span details = new Span(getTranslation("connections.list.details",
        getTranslation("connections.engine." + connection.engine().name()),
        environmentNames.getOrDefault(connection.environmentId(), "?")));
    details.addClassName("lbui-text-tertiary");
    Div text = new Div(name, details);
    text.addClassName("lbui-connection-text");
    Div row = new Div(text);
    row.addClassName("lbui-connection-row");
    Optional.ofNullable(lastTests.get(connection.id())).ifPresent(result -> row.add(statusPill(result)));
    return row;
  }

  private Pill statusPill(ConnectionTestResult result) {
    if (result.success()) {
      return new Pill(getTranslation("connections.status.ok"));
    }
    return new Pill(result.errorCodeOptional().map(Enum::name)
        .orElseGet(() -> getTranslation("connections.status.failed")), Pill.Kind.ERROR);
  }
}
