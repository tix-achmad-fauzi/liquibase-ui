package io.github.liquibaseui.app.view.promote;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.HasComponents;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import io.github.liquibaseui.app.view.promote.PromoteLoader.Model;
import io.github.liquibaseui.core.domain.operation.GateBlockCode;
import io.github.liquibaseui.core.domain.operation.PromotionGateResult;

/**
 * The PROMOTABLE PREFIX card of mockup 3 (docs/v13 G16: one tinted card, no header strip): how many changesets a promotion applies, why, the gate
 * override (start or remove) and the approval state of the previewed plan.
 */
class PrefixCard extends Composite<Div> {

  private final Span count = new Span();
  private final Paragraph explanation = new Paragraph();
  private final Badge approval = new Badge();
  private final Button override = new Button();
  private final Button removeOverride = new Button();
  private final Div actionSlot = new Div();

  PrefixCard(Runnable onOverride, Runnable onRemoveOverride) {
    Div card = getContent();
    card.setId("promote-prefix");
    card.addClassName("lbui-prefix-card");
    Span eyebrow = new Span(getTranslation("promote.prefix.title"));
    eyebrow.addClassNames("lbui-eyebrow", "lbui-promote-eyebrow");
    count.setId("promote-prefix-count");
    count.addClassName("lbui-promote-count");
    explanation.setId("promote-prefix-text");
    approval.setId("promote-approval");
    approval.setText(getTranslation("promote.approval.awaiting"));
    approval.setIcon(VaadinIcon.HOURGLASS.create());
    approval.addThemeVariants(BadgeVariant.WARNING);
    approval.setVisible(false);
    override.setId("promote-override");
    override.setText(getTranslation("promote.override.open"));
    override.addClassName("lbui-button--danger-outline");
    override.addClickListener(event -> onOverride.run());
    removeOverride.setId("promote-override-remove");
    removeOverride.setText(getTranslation("promote.override.remove"));
    removeOverride.addClickListener(event -> onRemoveOverride.run());
    actionSlot.addClassName("lbui-promote-slot");
    Div aside = new Div(actionSlot, override, removeOverride, approval);
    aside.addClassName("lbui-promote-aside");
    Div body = new Div(eyebrow, count, explanation, aside);
    body.addClassName("lbui-promote-summary");
    card.add(body);
  }

  /** Where the host places the Preview and Execute buttons, in the card's right column. */
  HasComponents actionSlot() {
    return actionSlot;
  }

  void show(Model model) {
    int promotable = model.promotableCount();
    count.setText(getTranslation("promote.prefix.count", promotable, model.changesets().size()));
    explanation.setText(explanation(model, promotable));
    override.setVisible(model.overridable());
    removeOverride.setVisible(model.overrideReason().isPresent());
    showApproval(true);
  }

  /** Shows "Awaiting approval" while the approval policy withholds the previewed plan. */
  void showApproval(boolean approved) {
    approval.setVisible(!approved);
  }

  private String explanation(Model model, int promotable) {
    String target = model.target().connection().name();
    String predecessor = model.predecessor()
        .map(value -> value.connection().map(connection -> connection.name()).orElse(value.environment().name()))
        .orElse("");
    if (model.predecessorFailure().isPresent()) {
      return getTranslation("promote.prefix.predecessorUnreadable", predecessor);
    }
    PromotionGateResult gate = model.gate().orElseThrow();
    if (model.overrideReason().isPresent()) {
      return getTranslation("promote.prefix.override", promotable, target, model.overrideReason().get());
    }
    String blockedAt = model.blockedAt().orElse("");
    if (GateRows.blockCode(gate).orElse(null) == GateBlockCode.TARGET_CHECKSUM_DRIFT) {
      return getTranslation("promote.prefix.targetDrift", target, blockedAt);
    }
    if (!gate.allowed()) {
      return promotable > 0
          ? getTranslation("promote.prefix.blockedWithPrefix", blockedAt, promotable)
          : getTranslation("promote.prefix.blocked", blockedAt);
    }
    if (promotable == 0) {
      return getTranslation("promote.prefix.nothing", target);
    }
    if (model.predecessor().isEmpty()) {
      return getTranslation("promote.prefix.lowestRank", target, promotable);
    }
    return getTranslation("promote.prefix.allowed", predecessor, promotable, target);
  }
}
