package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.store.preferences.UiPreferencesStore;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThemeServiceTest {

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
  void applyInitialTheme_whenNoPreferencePresent_loadsLightThemeByDefault() throws Exception {
    ThemeService service = new ThemeService(new UiPreferencesStore(tempDir));
    Scene scene = onFxThread(() -> new Scene(new StackPane()));

    onFxThread(() -> {
      service.applyInitialTheme(scene);
      return scene.getStylesheets();
    });

    List<String> stylesheets = scene.getStylesheets();
    assertTrue(stylesheets.stream().anyMatch(value -> value.endsWith("/css/app.css")));
    assertTrue(stylesheets.stream().anyMatch(value -> value.endsWith("/css/theme-light.css")));
    assertFalse(stylesheets.stream().anyMatch(value -> value.endsWith("/css/theme-dark.css")));
    assertEquals(ThemeService.Theme.LIGHT, service.activeTheme());
  }

  @Test
  void applyTheme_whenSwitchedAtRuntime_replacesStylesheetWithoutRestart() throws Exception {
    UiPreferencesStore store = new UiPreferencesStore(tempDir);
    ThemeService service = new ThemeService(store);
    Scene scene = onFxThread(() -> new Scene(new StackPane()));

    onFxThread(() -> {
      service.applyInitialTheme(scene);
      service.applyTheme(scene, ThemeService.Theme.DARK);
      return null;
    });

    List<String> stylesheets = scene.getStylesheets();
    assertFalse(stylesheets.stream().anyMatch(value -> value.endsWith("/css/theme-light.css")));
    assertTrue(stylesheets.stream().anyMatch(value -> value.endsWith("/css/theme-dark.css")));
    assertEquals(ThemeService.Theme.DARK, service.activeTheme());
    assertEquals("dark", store.loadTheme().orElseThrow());
  }

  private static <T> T onFxThread(FxCall<T> call) throws Exception {
    if (Platform.isFxApplicationThread()) {
      return call.run();
    }
    CountDownLatch latch = new CountDownLatch(1);
    AtomicReference<T> result = new AtomicReference<>();
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Platform.runLater(() -> {
      try {
        result.set(call.run());
      } catch (Throwable throwable) {
        failure.set(throwable);
      } finally {
        latch.countDown();
      }
    });
    assertTrue(latch.await(10, TimeUnit.SECONDS));
    if (failure.get() != null) {
      throw new RuntimeException(failure.get());
    }
    return result.get();
  }

  @FunctionalInterface
  private interface FxCall<T> {
    T run() throws Exception;
  }
}
