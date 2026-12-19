package io.github.liquibaseui.app.view.promote;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.SegmentedToggle;
import io.github.liquibaseui.app.view.promote.PromoteLoader.Target;
import java.util.List;
import java.util.Optional;

/**
 * The "Promote into" selector of Promote DDL (mockup 3): a segmented toggle of target environments,
 * the "Gate source" caption; "Promote into" is a sentence-case caption (G2), and the protected-environment banner for the selected target.
 */
class TargetBar extends Composite<Div> {

  private final SegmentedToggle<Target> targets;
  private final Span gateSource = new Span();
  private final Div protectedSlot = new Div();

  TargetBar() {
    targets = new SegmentedToggle<>(getTranslation("promote.target"), List.of(), target -> target.environment().name());
    targets.setId("promote-target");
    targets.setItemLabelGenerator(target -> target.environment().name());
    gateSource.setId("promote-gate-source");
    gateSource.addClassName("lbui-text-secondary");
    Span label = new Span(getTranslation("promote.target"));
    label.addClassName("lbui-caption");
    Div row = new Div(label, targets, gateSource);
    row.addClassName("lbui-target-bar");
    protectedSlot.setId("promote-protected");
    getContent().addClassName("lbui-target-bar-wrap");
    getContent().add(row, protectedSlot);
  }

  SegmentedToggle<Target> toggle() {
    return targets;
  }

  void setTargets(List<Target> available, Target selected) {
    targets.setItems(available);
    targets.setValue(selected);
  }

  Target value() {
    return targets.getValue();
  }

  void showGateSource(Optional<PromoteLoader.Predecessor> predecessor, Target target) {
    gateSource.setText(predecessor
        .map(value -> getTranslation("promote.gateSource",
            value.connection().map(connection -> connection.name()).orElse(value.environment().name()),
            String.valueOf(value.environment().rank().value())))
        .orElse(getTranslation("promote.gateSource.none", target.environment().name())));
  }

  /** Shows the protected-environment banner when {@code target} is protected, otherwise hides it. */
  void showProtection(Target target) {
    protectedSlot.removeAll();
    if (target != null && target.environment().protectedEnvironment()) {
      Banner banner = new Banner(Banner.Kind.ERROR,
          getTranslation("promote.protected", target.environment().name()));
      banner.getElement().setAttribute("id", "promote-protected-banner");
      protectedSlot.add(banner);
    }
  }
}
