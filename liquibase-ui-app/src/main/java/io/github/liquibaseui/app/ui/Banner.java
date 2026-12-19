package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import java.util.Locale;
import java.util.Objects;

/**
 * An error, warning, info or success banner with an icon and text (protected environment, DRIVER_MISSING, rollback
 * blocked). Error and warning are live-region alerts, info and success are status messages; the text must already be translated by the caller.
 */
public class Banner extends Composite<Div> {

  /** What the banner reports; decides icon, tint and the ARIA role. */
  public enum Kind {
    ERROR(VaadinIcon.EXCLAMATION_CIRCLE, "alert"),
    WARNING(VaadinIcon.WARNING, "alert"),
    INFO(VaadinIcon.INFO_CIRCLE, "status"),
    SUCCESS(VaadinIcon.CHECK_CIRCLE, "status");

    private final VaadinIcon icon;
    private final String role;

    Kind(VaadinIcon icon, String role) {
      this.icon = icon;
      this.role = role;
    }
  }

  private final Div body = new Div();
  private final Kind kind;

  public Banner(Kind kind, String text) {
    this.kind = Objects.requireNonNull(kind, "kind is required");
    Div root = getContent();
    root.addClassNames("lbui-banner", "lbui-banner--" + kind.name().toLowerCase(Locale.ROOT));
    root.getElement().setAttribute("role", kind.role);
    Component icon = kind.icon.create();
    icon.getElement().setAttribute("aria-hidden", "true");
    icon.getElement().getClassList().add("lbui-banner-icon");
    body.addClassName("lbui-banner-body");
    body.add(new Span(Objects.requireNonNull(text, "text is required")));
    root.add(icon, body);
  }

  public Kind kind() {
    return kind;
  }

  /** Adds more content (a mono coordinate, a remedy line) under the text. */
  public void add(Component... components) {
    body.add(components);
  }
}
