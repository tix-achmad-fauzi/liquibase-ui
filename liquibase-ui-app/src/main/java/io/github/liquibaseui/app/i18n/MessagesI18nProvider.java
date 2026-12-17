package io.github.liquibaseui.app.i18n;

import com.vaadin.flow.i18n.I18NProvider;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Vaadin {@link I18NProvider} over {@code i18n/messages_en.properties} (UTF-8, Java 9+ default).
 *
 * <p>Only English ships in v7 (PRD NG-V7i), so every locale resolves to the English bundle. A
 * missing key renders as {@code !key!} and logs a warning instead of failing the view.
 */
@Component
public class MessagesI18nProvider implements I18NProvider {

  static final String BUNDLE_BASE_NAME = "i18n.messages";
  static final Locale DEFAULT_LOCALE = Locale.ENGLISH;

  private static final Logger LOG = LoggerFactory.getLogger(MessagesI18nProvider.class);

  private final ResourceBundle bundle;

  public MessagesI18nProvider() {
    this.bundle = ResourceBundle.getBundle(
        BUNDLE_BASE_NAME,
        DEFAULT_LOCALE,
        ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES)
    );
  }

  @Override
  public List<Locale> getProvidedLocales() {
    return List.of(DEFAULT_LOCALE);
  }

  @Override
  public String getTranslation(String key, Locale locale, Object... params) {
    if (key == null || key.isBlank()) {
      return "";
    }
    String pattern;
    try {
      pattern = bundle.getString(key);
    } catch (MissingResourceException exception) {
      LOG.warn("Missing i18n key: {}", key);
      return "!" + key + "!";
    }
    if (params == null || params.length == 0) {
      return pattern;
    }
    return new MessageFormat(pattern, DEFAULT_LOCALE).format(params);
  }

  /** True when the bundle defines {@code key}; used by key-coverage tests. */
  public boolean hasKey(String key) {
    return key != null && bundle.containsKey(key);
  }
}
