package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.service.ThemeService;
import io.github.liquibaseui.store.preferences.UiPreferencesStore;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsVaultControllerTest {

  private static final AtomicBoolean FX_STARTED = new AtomicBoolean(false);

  @BeforeAll
  static void startFxToolkit() throws Exception {
    if (FX_STARTED.compareAndSet(false, true)) {
      try {
        CountDownLatch latch = new CountDownLatch(1);
        Platform.startup(latch::countDown);
        assertTrue(latch.await(10, TimeUnit.SECONDS));
      } catch (IllegalStateException ignored) {
        // Toolkit already started by another JavaFX test class in the same JVM.
      }
    }
  }

  @TempDir
  Path tempDir;

  @Test
  void toggleThemeAction_whenToggled_persistsPreferenceAndUpdatesThemeLabel() throws Exception {
    UiPreferencesStore store = new UiPreferencesStore(tempDir);
    ThemeService themeService = new ThemeService(store);
    SettingsVaultController controller = new SettingsVaultController(themeService);

    onFxThread(() -> {
      Label vaultLabel = new Label();
      CheckBox toggle = new CheckBox();
      Label activeThemeLabel = new Label();
      ResourceBundle resources = ResourceBundle.getBundle("i18n.messages", Locale.ENGLISH);
      VBox root = new VBox(toggle, vaultLabel, activeThemeLabel);
      Scene scene = new Scene(root);

      setField(controller, "vaultStateLabel", vaultLabel);
      setField(controller, "darkThemeToggle", toggle);
      setField(controller, "activeThemeLabel", activeThemeLabel);
      setField(controller, "resources", resources);

      controller.initialize();
      assertFalse(toggle.isSelected());
      assertTrue(activeThemeLabel.getText().contains("Light"));

      toggle.setSelected(true);
      controller.toggleThemeAction();
      assertTrue(activeThemeLabel.getText().contains("Dark"));
      assertTrue(scene.getStylesheets().stream().anyMatch(value -> value.endsWith("/css/theme-dark.css")));
    });

    assertTrue(store.loadTheme().orElse("").equals("dark"));
  }

  private static void setField(Object target, String fieldName, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static void onFxThread(FxAction action) throws Exception {
    if (Platform.isFxApplicationThread()) {
      action.run();
      return;
    }
    CountDownLatch latch = new CountDownLatch(1);
    final Throwable[] failure = new Throwable[1];
    Platform.runLater(() -> {
      try {
        action.run();
      } catch (Throwable throwable) {
        failure[0] = throwable;
      } finally {
        latch.countDown();
      }
    });
    assertTrue(latch.await(10, TimeUnit.SECONDS));
    if (failure[0] != null) {
      throw new RuntimeException(failure[0]);
    }
  }

  @FunctionalInterface
  private interface FxAction {
    void run() throws Exception;
  }
}
