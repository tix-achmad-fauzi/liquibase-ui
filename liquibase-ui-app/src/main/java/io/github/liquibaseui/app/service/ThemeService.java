package io.github.liquibaseui.app.service;

import io.github.liquibaseui.store.preferences.UiPreferencesStore;
import java.util.List;
import java.util.Objects;
import javafx.scene.Scene;
import org.springframework.stereotype.Component;

@Component
public class ThemeService {

  private static final String APP_STYLESHEET = resource("/css/app.css");
  private static final String LIGHT_STYLESHEET = resource("/css/theme-light.css");
  private static final String DARK_STYLESHEET = resource("/css/theme-dark.css");

  private final UiPreferencesStore preferencesStore;
  private Theme activeTheme;

  public ThemeService() {
    this(new UiPreferencesStore());
  }

  public ThemeService(UiPreferencesStore preferencesStore) {
    this.preferencesStore = Objects.requireNonNull(preferencesStore, "preferencesStore is required");
    this.activeTheme = Theme.fromId(preferencesStore.loadTheme().orElse(Theme.LIGHT.id));
  }

  public Theme activeTheme() {
    return activeTheme;
  }

  public void applyInitialTheme(Scene scene) {
    applyTheme(scene, activeTheme, false);
  }

  public void applyTheme(Scene scene, Theme theme) {
    applyTheme(scene, theme, true);
  }

  private void applyTheme(Scene scene, Theme theme, boolean persistPreference) {
    Objects.requireNonNull(scene, "scene is required");
    Objects.requireNonNull(theme, "theme is required");

    List<String> stylesheets = scene.getStylesheets();
    if (!stylesheets.contains(APP_STYLESHEET)) {
      stylesheets.add(APP_STYLESHEET);
    }
    stylesheets.remove(LIGHT_STYLESHEET);
    stylesheets.remove(DARK_STYLESHEET);
    stylesheets.add(theme.stylesheet);
    activeTheme = theme;
    if (persistPreference) {
      preferencesStore.saveTheme(theme.id);
    }
  }

  private static String resource(String path) {
    return Objects.requireNonNull(ThemeService.class.getResource(path), "Missing stylesheet: " + path)
        .toExternalForm();
  }

  public enum Theme {
    LIGHT("light", LIGHT_STYLESHEET),
    DARK("dark", DARK_STYLESHEET);

    private final String id;
    private final String stylesheet;

    Theme(String id, String stylesheet) {
      this.id = id;
      this.stylesheet = stylesheet;
    }

    public String id() {
      return id;
    }

    public static Theme fromId(String id) {
      if (id == null) {
        return LIGHT;
      }
      String normalized = id.trim().toLowerCase();
      if ("dark".equals(normalized)) {
        return DARK;
      }
      return LIGHT;
    }
  }
}
