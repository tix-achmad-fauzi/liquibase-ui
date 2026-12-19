package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import java.util.Objects;

/**
 * Short notifications in the design's toast style: bottom center, dark color scheme (set for every
 * notification by {@code --aura-notification-color-scheme} in liquibase-ui.css). Text must already
 * be translated and must never carry a secret. Each toast lasts 5 seconds and carries a class
 * ({@code lbui-toast--success}, {@code --warning} or {@code --info}) that liquibase-ui.css turns
 * into a leading icon. The icon is a decorative CSS glyph, so the notification's text stays the
 * only accessible content.
 */
public final class Toasts {

  public static final int DURATION_MS = 5000;

  private Toasts() {
  }

  public static void show(String text, NotificationVariant variant) {
    create(text, variant).open();
  }

  /** The toast, not yet opened. */
  static Notification create(String text, NotificationVariant variant) {
    Notification notification = new Notification(Objects.requireNonNull(text, "text is required"), DURATION_MS,
        Notification.Position.BOTTOM_CENTER);
    notification.addThemeVariants(Objects.requireNonNull(variant, "variant is required"));
    notification.addClassName(iconClass(variant));
    return notification;
  }

  /** The class that selects the leading icon: a check for success, a warning sign for warning and error, info otherwise. */
  static String iconClass(NotificationVariant variant) {
    return switch (variant) {
      case SUCCESS, LUMO_SUCCESS -> "lbui-toast--success";
      case WARNING, ERROR, LUMO_WARNING, LUMO_ERROR -> "lbui-toast--warning";
      case INFO, LUMO_PRIMARY, LUMO_CONTRAST -> "lbui-toast--info";
    };
  }
}
