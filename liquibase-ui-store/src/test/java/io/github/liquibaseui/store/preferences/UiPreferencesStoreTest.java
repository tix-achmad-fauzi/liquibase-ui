package io.github.liquibaseui.store.preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UiPreferencesStoreTest {

  @TempDir
  Path tempDir;

  @Test
  void loadTheme_whenNoPreferenceSaved_returnsEmpty() {
    UiPreferencesStore store = new UiPreferencesStore(tempDir);

    assertTrue(store.loadTheme().isEmpty());
  }

  @Test
  void saveTheme_whenValueStored_canBeReadBack() {
    UiPreferencesStore store = new UiPreferencesStore(tempDir);

    store.saveTheme("dark");

    assertEquals("dark", store.loadTheme().orElseThrow());
  }
}
