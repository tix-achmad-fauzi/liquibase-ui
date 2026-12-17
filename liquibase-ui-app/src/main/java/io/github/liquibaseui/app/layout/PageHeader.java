package io.github.liquibaseui.app.layout;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.navigation.NavDestination;
import java.util.Objects;

/** Page title and subtitle in the navbar, from the current destination's i18n keys. */
public class PageHeader extends Div {

  private final H1 title = new H1();
  private final Span subtitle = new Span();

  public PageHeader() {
    addClassName("lbui-page-header");
    title.setId("page-title");
    title.addClassName("lbui-page-title");
    subtitle.setId("page-subtitle");
    subtitle.addClassName("lbui-page-subtitle");
    add(title, subtitle);
  }

  public void show(NavDestination destination) {
    Objects.requireNonNull(destination, "destination is required");
    title.setText(getTranslation(destination.labelKey()));
    subtitle.setText(getTranslation(destination.subtitleKey()));
  }

  public void clear() {
    title.setText("");
    subtitle.setText("");
  }

  String titleText() {
    return title.getText();
  }

  String subtitleText() {
    return subtitle.getText();
  }
}
