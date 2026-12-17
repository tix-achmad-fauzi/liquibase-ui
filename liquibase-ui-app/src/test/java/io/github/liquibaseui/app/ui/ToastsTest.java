package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import org.junit.jupiter.api.Test;

class ToastsTest {

  @Test
  void create_givesABottomCenterToastWithTheVariant() {
    Notification toast = Toasts.create("Copied", NotificationVariant.SUCCESS);
    assertThat(toast.getPosition()).isEqualTo(Notification.Position.BOTTOM_CENTER);
    assertThat(toast.getDuration()).isEqualTo(Toasts.DURATION_MS);
    assertThat(toast.getElement().getThemeList()).contains("success");
    assertThat(toast.isOpened()).isFalse();
  }
}
