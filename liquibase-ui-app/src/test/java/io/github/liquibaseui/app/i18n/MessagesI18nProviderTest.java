package io.github.liquibaseui.app.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.error.ErrorCode;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class MessagesI18nProviderTest {

  private final MessagesI18nProvider provider = new MessagesI18nProvider();

  @Test
  void getProvidedLocales_returnsEnglishOnly() {
    assertEquals(List.of(Locale.ENGLISH), provider.getProvidedLocales());
  }

  @Test
  void getTranslation_whenKeyExists_returnsMessage() {
    assertEquals("Workspace", provider.getTranslation("nav.workspace", Locale.ENGLISH));
  }

  @Test
  void getTranslation_whenParamsGiven_formatsMessage() {
    assertEquals("3 uncommitted", provider.getTranslation("shell.uncommittedBadge", Locale.ENGLISH, 3));
  }

  @Test
  void getTranslation_whenOtherLocaleRequested_fallsBackToEnglish() {
    assertEquals("Workspace", provider.getTranslation("nav.workspace", Locale.GERMAN));
    assertEquals("Workspace", provider.getTranslation("nav.workspace", null));
  }

  @Test
  void everyErrorCode_hasALocalizedMessage() {
    for (ErrorCode code : ErrorCode.values()) {
      String message = provider.getTranslation("error." + code.name(), Locale.ENGLISH);
      assertFalse(message.startsWith("!"), "missing message for error." + code.name());
    }
  }

  @Test
  void getTranslation_whenKeyMissing_returnsMarkedKey() {
    assertEquals("!does.not.exist!", provider.getTranslation("does.not.exist", Locale.ENGLISH));
  }

  @Test
  void getTranslation_whenKeyNullOrBlank_returnsEmpty() {
    assertEquals("", provider.getTranslation(null, Locale.ENGLISH));
    assertEquals("", provider.getTranslation(" ", Locale.ENGLISH));
  }

  @Test
  void hasKey_reportsBundleMembership() {
    assertTrue(provider.hasKey("shell.productName"));
    assertFalse(provider.hasKey("does.not.exist"));
    assertFalse(provider.hasKey(null));
  }
}
