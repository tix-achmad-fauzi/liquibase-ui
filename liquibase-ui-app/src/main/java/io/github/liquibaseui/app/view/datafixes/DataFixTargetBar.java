package io.github.liquibaseui.app.view.datafixes;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.SegmentedToggle;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import java.util.List;

/**
 * The "Target connection" selector of Data fixes (mockup 4): a segmented toggle, the "no promotion
 * state is consulted" caption, and the protected-environment banner for the selected target.
 */
class DataFixTargetBar extends Composite<Div> {

  private final SegmentedToggle<DatabaseConnection> targets;
  private final Div protectedSlot = new Div();

  DataFixTargetBar(String trackingTable) {
    targets = new SegmentedToggle<>(getTranslation("datafixes.target"), List.of(), DatabaseConnection::name);
    targets.setId("datafixes-target");
    targets.setItemLabelGenerator(DatabaseConnection::name);
    Span label = new Span(getTranslation("datafixes.target"));
    label.addClassName("lbui-caption");
    Span note = new Span(getTranslation("datafixes.note", trackingTable));
    note.setId("datafixes-note");
    note.addClassName("lbui-text-secondary");
    Div row = new Div(label, targets, note);
    row.addClassName("lbui-target-bar");
    protectedSlot.setId("datafixes-protected");
    getContent().addClassName("lbui-target-bar-wrap");
    getContent().add(row, protectedSlot);
  }

  SegmentedToggle<DatabaseConnection> toggle() {
    return targets;
  }

  void setTargets(List<DatabaseConnection> connections, DatabaseConnection selected) {
    targets.setItems(connections);
    targets.setValue(selected);
  }

  DatabaseConnection value() {
    return targets.getValue();
  }

  void showProtection(DatabaseConnection target, boolean protectedEnvironment) {
    protectedSlot.removeAll();
    if (target != null && protectedEnvironment) {
      Banner banner = new Banner(Banner.Kind.ERROR, getTranslation("datafixes.protected", target.name()));
      banner.getElement().setAttribute("id", "datafixes-protected-banner");
      protectedSlot.add(banner);
    }
  }
}
