package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import java.util.Objects;

/**
 * Short notifications in the design's toast style: bottom center, dark color scheme (set for every
 * notification by {@code --aura-notification-color-scheme} in liquibase-ui.css). Text must already
 * be translated and must never carry a secret.
 */
public final class Toasts {

  public static final int DURATION_MS = 3000;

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
    return notification;
  }
}
