package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.html.Span;
import java.util.Objects;

/**
 * A bordered panel with a grey header strip (docs/v8 PLAN Task 3): title, optional subtitle and an
 * optional actions slot, then the body. It wraps a {@link Card}, so the title stays readable through
 * {@code Card#getTitleAsText()}. Styling is the {@code lbui-panel} rules in liquibase-ui.css.
 */
public class Panel extends Composite<Card> {

  /** An untitled panel; a {@link Composite} content type needs this constructor. */
  public Panel() {
    getContent().addClassName("lbui-panel");
  }

  public Panel(String title) {
    this();
    setTitle(title);
  }

  public void setTitle(String title) {
    getContent().setTitle(Objects.requireNonNull(title, "title is required"));
  }

  /** Small secondary text under the title; {@code null} or blank clears it. */
  public void setSubtitle(String subtitle) {
    if (subtitle == null || subtitle.isBlank()) {
      getContent().setSubtitle((Component) null);
      return;
    }
    Span text = new Span(subtitle);
    getContent().setSubtitle(text);
  }

  /** Puts one component (a button, a pill, a row of them) at the right end of the header. */
  public void setActions(Component actions) {
    getContent().setHeaderSuffix(actions);
  }

  public void add(Component... components) {
    getContent().add(components);
  }

  public void removeAll() {
    getContent().removeAll();
  }
}
