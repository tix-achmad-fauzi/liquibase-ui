package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.notification.NotificationVariant;
import io.github.liquibaseui.app.ui.Toasts;
import io.github.liquibaseui.core.error.ErrorCode;

/** Toasts of the Connections screen: translated texts, and {@code error.<CODE>} for failures. */
final class Notices {


  private final Component owner;

  Notices(Component owner) {
    this.owner = owner;
  }

  void error(ErrorCode code) {
    notify("error." + code.name(), NotificationVariant.ERROR);
  }

  void notify(String key, NotificationVariant variant) {
    show(owner.getTranslation(key), variant);
  }

  void show(String text, NotificationVariant variant) {
    Toasts.show(text, variant);
  }
}
