package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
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

  @Test
  void duration_isFiveSeconds() {
    assertThat(Toasts.DURATION_MS).isEqualTo(5000);
  }

  @Test
  void create_carriesTheIconClassOfItsVariant() {
    assertThat(classes(NotificationVariant.SUCCESS)).contains("lbui-toast--success");
    assertThat(classes(NotificationVariant.WARNING)).contains("lbui-toast--warning");
    assertThat(classes(NotificationVariant.ERROR)).contains("lbui-toast--warning");
    assertThat(classes(NotificationVariant.INFO)).contains("lbui-toast--info");
    for (NotificationVariant variant : NotificationVariant.values()) {
      assertThat(Toasts.iconClass(variant)).as(variant.name()).startsWith("lbui-toast--");
    }
  }

  @Test
  void create_keepsTheTextAsTheOnlyContent() {
    Notification toast = Toasts.create("Copied", NotificationVariant.SUCCESS);
    assertThat(toast.getElement().getProperty("text")).isEqualTo("Copied");
    assertThat(toast.getElement().getChildCount()).isZero();
  }

  /** Every toast goes through {@link Toasts}, so position, duration and icon cannot drift per call site (docs/v13 G30). */
  @Test
  void noClassOutsideToasts_buildsANotificationItself() throws IOException {
    Path sources = Path.of("src/main/java/io/github/liquibaseui/app");
    try (Stream<Path> files = Files.walk(sources)) {
      List<String> offenders = files
          .filter(path -> path.toString().endsWith(".java") && !path.endsWith("ui/Toasts.java"))
          .filter(path -> {
            try {
              String source = Files.readString(path);
              return source.contains("new Notification(") || source.contains("Notification.show(");
            } catch (IOException failure) {
              throw new java.io.UncheckedIOException(failure);
            }
          })
          .map(Path::toString)
          .toList();
      assertThat(offenders).isEmpty();
    }
  }

  private static java.util.Set<String> classes(NotificationVariant variant) {
    return Toasts.create("x", variant).getClassNames();
  }
}
