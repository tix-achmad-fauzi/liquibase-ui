package io.github.liquibaseui.app.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** AC21 (part): the Aura token stylesheet keeps the legacy tokens a rule uses, and the v8 aliases use Aura properties only. */
class StylesheetTokensTest {

  private static final Path STYLESHEET =
      Path.of("src/main/resources/META-INF/resources").resolve(AppShell.APP_STYLESHEET);
  private static final Pattern ALIAS =
      Pattern.compile("--lbui-((?:surface|line|text|tint)[a-z0-9-]*):\\s*([^;]+);");
  private static final Pattern TOKEN = Pattern.compile(
      "--lbui-color-([a-z0-9-]+):\\s*light-dark\\((#[0-9a-fA-F]{6}),\\s*(#[0-9a-fA-F]{6})\\);");

  @Test
  void stylesheet_keepsOnlyLegacyTokensThatARuleUses() throws IOException {
    Map<String, String[]> tokens = tokens();
    String css = Files.readString(STYLESHEET);

    // v8 retired the 68 unused legacy tokens (docs/v8 Task 19); one is still referenced.
    assertEquals(1, tokens.size());
    assertToken(tokens, "matrix-unavailable-text", "#666666", "#94a3b8");
    for (String name : tokens.keySet()) {
      assertTrue(css.contains("var(--lbui-color-" + name + ")"), name + " is defined but no rule uses it");
    }
  }

  @Test
  void designAliases_areBuiltFromAuraPropertiesOnly() throws IOException {
    Matcher matcher = ALIAS.matcher(Files.readString(STYLESHEET));
    int aliases = 0;
    while (matcher.find()) {
      aliases++;
      String value = matcher.group(2);
      assertFalse(value.contains("#") || value.contains("rgb(") || value.contains("hsl("),
          matcher.group(1) + " must use Aura properties, not a literal color: " + value);
      assertTrue(value.contains("--aura-") || value.contains("--vaadin-") || matcher.group(1).equals("font-mono"),
          matcher.group(1) + " must derive from an Aura or Vaadin property: " + value);
    }
    assertTrue(aliases > 10, "alias block not found");
  }

  @Test
  void stylesheet_mapsAuraCorePropertiesForBothSchemes() throws IOException {
    String css = Files.readString(STYLESHEET);

    assertTrue(css.contains("--aura-background-color-light: #f5f7fb;"));
    assertTrue(css.contains("--aura-background-color-dark: #0f172a;"));
    assertTrue(css.contains("--aura-accent-color-light: #2357ff;"));
    assertTrue(css.contains("--aura-accent-color-dark: #3b82f6;"));
  }

  private static Map<String, String[]> tokens() throws IOException {
    Map<String, String[]> tokens = new LinkedHashMap<>();
    Matcher matcher = TOKEN.matcher(Files.readString(STYLESHEET));
    while (matcher.find()) {
      tokens.put(matcher.group(1), new String[] {matcher.group(2), matcher.group(3)});
    }
    return tokens;
  }

  private static void assertToken(Map<String, String[]> tokens, String name, String light, String dark) {
    String[] values = tokens.get(name);
    assertEquals(light, values[0], name + " light");
    if (dark != null) {
      assertEquals(dark, values[1], name + " dark");
    }
  }
}
