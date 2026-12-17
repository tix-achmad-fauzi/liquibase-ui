---
name: i18n-localization
description: >
  Guide Claude on Vaadin 25 Flow i18n with I18NProvider, translation properties,
  LocaleChangeObserver, and RTL support. This skill should be used when the user asks to
  "localize", "internationalize", "add i18n", "add translations", "use getTranslation",
  "implement I18NProvider", "add locale switching", "translate UI strings", "add language
  support", "handle Accept-Language", "implement LocaleChangeObserver", or "support RTL /
  right-to-left". Also trigger when planning or reviewing work that externalizes hardcoded
  captions, labels, notifications, or validation messages in Vaadin Flow views.
version: 0.1.0
---

# Vaadin 25 Flow — i18n & Localization

Use the Vaadin MCP tools (`search_vaadin_docs`, `get_component_java_api`) to look up the latest
documentation whenever uncertain about a specific API detail. Always set `vaadin_version` to `"25"`
and `ui_language` to `"java"`.

Official reference: [Localization](https://vaadin.com/docs/latest/flow/advanced/i18n-localization)

## When to Use This Skill vs. Others

**This skill covers:** translation bundles, `I18NProvider`, `getTranslation()`, locale selection,
`LocaleChangeObserver`, user-driven locale changes, and RTL (`UI.setDirection`).

**Use `forms-and-validation` instead** for Binder setup, validators, and converters — but call
`getTranslation()` inside validator messages and field labels when strings are localized.

**Use `views-and-navigation` instead** for `@Route`, layouts, and navigation — but implement
`LocaleChangeObserver` on views/layouts that display localized text.

**Use `theming` instead** for Aura tokens and dark mode — but use this skill when RTL requires
CSS logical properties or `:host([dir="rtl"])` overrides in custom styles.

## Farinix project notes

- Stack: Vaadin 25 Flow + Spring Boot; no general REST API.
- **Current state:** UI strings are mostly hardcoded; currency formatting uses fixed
  `Locale.forLanguageTag("id-ID")` per AGENTS.md. Do not introduce locale switching for currency
  unless PRD/TECH explicitly require it.
- When adding i18n to Farinix, keep business identifiers (job codes, invoice numbers)
  locale-neutral;
  localize labels, messages, and formatters only.

## Quick start — DefaultI18NProvider (recommended)

Since Vaadin 24.3, **`DefaultI18NProvider`** auto-discovers bundles — no custom provider needed for
basic apps.

1. Add property files under `src/main/resources/vaadin-i18n/`:
    - `translations.properties` — default fallback
    - `translations_id_ID.properties`, `translations_en.properties`, etc.

2. File naming: `translations` prefix + optional `_language`, `_country`, `_variant`
   (1–3 parts supported).

3. Use keys in Java:

```java
public class JobListView extends VerticalLayout implements LocaleChangeObserver {

    private final H2 title = new H2();

    public JobListView() {
        add(title);
    }

    @Override
    public void localeChange(LocaleChangeEvent event) {
        title.setText(getTranslation("jobs.list.title"));
    }
}
```

4. Parameterized messages use `{0}`, `{1}`, … (Java `MessageFormat`):

```properties
jobs.welcome=Welcome, {0}
```

```java
getTranslation("jobs.welcome", user.getDisplayName());
```

## Locale selection for new sessions

On first request, Vaadin matches `I18NProvider.getProvidedLocales()` against the browser
`Accept-Language` header:

1. Exact match (language + country)
2. Language-only match
3. First locale from `getProvidedLocales()`
4. If empty → `Locale.getDefault()`

Order matters: put the intended default locale **first** in `getProvidedLocales()` when using a
custom provider.

## LocaleChangeObserver — when and how

Implement `LocaleChangeObserver` on any component that owns localized text (views, layouts, dialogs,
reusable components with captions).

**Notification timing:** `localeChange()` runs on attach/navigation **before** `onAttach()`, with
URL
parameters already available.

**Pattern for views with many widgets:**

```java
@Override
public void localeChange(LocaleChangeEvent event) {
    pageTitle.setText(getTranslation("settings.title"));
    saveButton.setText(getTranslation("common.save"));
    nameField.setLabel(getTranslation("settings.name"));
    grid.getColumnByKey("status").setHeader(getTranslation("common.status"));
}
```

**Without `LocaleChangeObserver`:** constructor-time `getTranslation()` works only for the initial
locale; text will **not** refresh when locale changes.

## Custom I18NProvider (Spring Boot)

Use a custom provider when you need explicit locale lists, multiple bundle prefixes, database-backed
translations, or logging/fallback behavior beyond the default.

```java
@Component
public class TranslationProvider implements I18NProvider {

    public static final String BUNDLE_PREFIX = "translate";

    private static final List<Locale> LOCALES = List.of(
            Locale.forLanguageTag("id-ID"),
            Locale.UK
    );

    @Override
    public List<Locale> getProvidedLocales() {
        return LOCALES;
    }

    @Override
    public String getTranslation(String key, Locale locale, Object... params) {
        if (key == null) {
            return "";
        }
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE_PREFIX, locale);
        String value = bundle.getString(key);
        return params.length > 0 ? MessageFormat.format(value, params) : value;
    }
}
```

**Spring Boot:** annotate with `@Component` — Vaadin Spring picks up any `I18NProvider` bean
automatically. **Do not** set `vaadin.i18n.provider` unless using a non-Spring registration path.

For non-Spring or explicit override:

```terminal
./mvnw spring-boot:run -Dvaadin.i18n.provider=com.example.TranslationProvider
```

Custom providers may use any bundle prefix and classpath location (e.g.
`src/main/resources/translate*.properties`).

## Key naming conventions

Use hierarchical dot-separated keys:

```properties
common.save=Save
common.cancel=Cancel
jobs.list.title=Repair Jobs
jobs.form.customer=Customer
validation.required=This field is required
notification.saved=Changes saved
```

- Reuse `common.*` for shared actions and labels.
- Mirror package/feature structure (`jobs.*`, `pos.*`, `settings.*`).
- Keep keys stable; change only property values per locale.
- Avoid embedding locale-specific formatting in translation strings — format numbers/dates in Java.

## Localizing common UI surfaces

| Surface               | Approach                                                                                                   |
|-----------------------|------------------------------------------------------------------------------------------------------------|
| `@PageTitle`          | Set in `localeChange()` via `UI.getCurrent().getPage().setTitle(getTranslation(...))` or dynamic title API |
| Button / field labels | `setText` / `setLabel` in `localeChange()`                                                                 |
| Grid columns          | Update `setHeader` in `localeChange()`                                                                     |
| Notifications         | `Notification.show(getTranslation("key"))` at show time                                                    |
| ConfirmDialog         | Set header/text/confirm/cancel in `localeChange()` or factory method                                       |
| Binder validators     | Use lambdas that call `getTranslation()` so messages reflect current locale                                |
| Enum display          | Map enum → translation key; refresh in `localeChange()`                                                    |

## User-initiated locale change

When the user picks a language (e.g. settings page):

```java
UI.getCurrent().setLocale(selectedLocale);
```

All attached `LocaleChangeObserver` instances receive `localeChange()`. Ensure the main layout also
updates `UI.setDirection` (see RTL below).

Persist preference in session or user profile if required by PRD; restore on login before first view
render.

## Right-to-left (RTL) support

Vaadin components support RTL when `UI.setDirection(Direction.RIGHT_TO_LEFT)` is set.

**Main layout — respond to locale changes:**

```java
public class MainLayout extends AppLayout implements LocaleChangeObserver {

    @Override
    public void localeChange(LocaleChangeEvent event) {
        UI ui = event.getUI();
        if ("ar".equals(event.getLocale().getLanguage())) {
            ui.setDirection(Direction.RIGHT_TO_LEFT);
        } else {
            ui.setDirection(Direction.LEFT_TO_RIGHT);
        }
    }
}
```

Use `.equals()` on language codes — never `==` on String literals.

**Custom CSS in `styles.css`:**
prefer [CSS logical properties](https://developer.mozilla.org/en-US/docs/Web/CSS/CSS_logical_properties_and_values)
(`padding-inline-start`, `margin-inline-end`, `inset-inline-start`) over physical `left`/`right`.
For legacy rules, add `:host([dir="rtl"])` or `[dir="rtl"]` overrides.

**Custom web components:** extend `DirMixin` from `@vaadin/component-base` if not using Vaadin's
`ElementMixin`.

**Keyboard navigation:** invert horizontal arrow-key increment when `dir === 'rtl'`.

## Testing checklist

- [ ] All supported locales have complete key sets (no missing keys at runtime)
- [ ] Views implementing `LocaleChangeObserver` refresh all visible strings
- [ ] Parameterized messages render correctly for each locale
- [ ] User locale switch updates UI without stale hardcoded text
- [ ] RTL locales flip layout direction; custom CSS checked
- [ ] UI unit tests: call `localeChange` or set locale on test UI before assertions

For browser-free view tests, see `ui-unit-testing` skill.

## Anti-patterns

| Do not                                                          | Do instead                                          |
|-----------------------------------------------------------------|-----------------------------------------------------|
| Hardcode user-visible strings in production views               | Property keys + `getTranslation()`                  |
| Call `getTranslation()` only in constructor for dynamic locales | Implement `LocaleChangeObserver`                    |
| Mix translation keys and literal fallbacks inconsistently       | One key per string; handle missing keys in provider |
| Use `==` for locale language comparison                         | `"ar".equals(locale.getLanguage())`                 |
| Localize stored domain data (status enum names in DB)           | Localize display labels only                        |
| Change Farinix currency locale without PRD approval            | Keep IDR formatting per AGENTS.md unless specified  |

## Implementation workflow

1. Inventory user-visible strings in scope (views, dialogs, notifications, validation messages).
2. Add keys to `vaadin-i18n/translations.properties` (+ locale variants).
3. Replace literals with `getTranslation()`; add `LocaleChangeObserver` where locale can change.
4. Register custom `I18NProvider` only if default discovery is insufficient.
5. Wire locale picker (if required) → `UI.setLocale()` + direction update in main layout.
6. Verify each supported locale and run targeted tests.
