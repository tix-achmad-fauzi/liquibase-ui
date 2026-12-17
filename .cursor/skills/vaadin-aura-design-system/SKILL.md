---
name: vaadin-aura-design-system
description: >
  Guides design and implementation of Vaadin applications using the Aura theme. Use when building
  or designing Vaadin Flow views with Aura; when the user mentions Aura, Aura tokens, Aura color
  scheme, Aura surface/accent, Aura App Layout, Instrument Sans, or the Aura Figma library;
  when choosing AURA_* component variants; or when styling custom UI with --aura-* and --vaadin-*
  properties. Do NOT use for Lumo-specific work—see vaadin-design-system or theming skills.
version: 0.1.0
---

# Vaadin Aura Design System

Default stack: **Vaadin Flow (Java)** + **Aura theme**. Full reference:
[DESIGN-AURA.md](../../../DESIGN-AURA.md).

Official docs:

- [Aura overview](https://vaadin.com/docs/latest/styling/themes/aura)
- [Color](https://vaadin.com/docs/latest/styling/themes/aura/color)
- [Typography](https://vaadin.com/docs/latest/styling/themes/aura/typography)
- [App Layout](https://vaadin.com/docs/latest/styling/themes/aura/app-layout)
- [Other properties](https://vaadin.com/docs/latest/styling/themes/aura/other)

Use Vaadin MCP tools (`search_vaadin_docs`, `get_component_styling`) with `vaadin_version: "25"`
and `ui_language: "java"` when uncertain about APIs.

## Enabling Aura

```java
import com.vaadin.flow.theme.aura.Aura;

@StyleSheet(Aura.STYLESHEET)
@StyleSheet("styles.css")
public class Application implements AppShellConfigurator {
}
```

Load order: `Aura.STYLESHEET` **before** app CSS. Aura has **no** utility stylesheet—do not load
`Lumo.UTILITY_STYLESHEET`.

## Core customizable properties

| Property                        | Default               | Range / notes                                   |
|---------------------------------|-----------------------|-------------------------------------------------|
| `--aura-background-color-light` | (computed)            | Primary light background                        |
| `--aura-background-color-dark`  | (computed)            | Primary dark background                         |
| `--aura-accent-color-light`     | `--aura-blue`         | Accent for light scheme                         |
| `--aura-accent-color-dark`      | `--aura-blue`         | Accent for dark scheme                          |
| `--aura-contrast-level`         | `1`                   | `0`–`5`; text/border contrast                   |
| `--aura-base-font-size`         | `14`                  | Unitless px; computes type scale                |
| `--aura-base-line-height`       | `1.4`                 | Unitless; computes line heights                 |
| `--aura-font-family`            | Instrument Sans stack | Override for branding                           |
| `--aura-base-size`              | (computed)            | `12`–`24`; gap/padding density                  |
| `--aura-base-radius`            | (computed)            | `0`–`10`; border radius                         |
| `--aura-surface-level`          | `1`                   | On `aura-surface` elements; negative = recessed |
| `--aura-surface-opacity`        | `0.5`                 | On `aura-surface` elements                      |
| `--aura-app-layout-inset`       | (non-zero)            | Use `0px` for full-bleed; needs unit for zero   |
| `--aura-app-layout-radius`      | (base L)              | Content area radius when inset > 0              |

Customize `-light`/`-dark` suffixed properties; consume un-suffixed properties in CSS.

## Color system

### Palette (seven colors)

`--aura-neutral`, `--aura-red`, `--aura-orange`, `--aura-yellow`, `--aura-green`, `--aura-blue`,
`--aura-purple` — each with optional `*-text` variant for readable text on backgrounds.

### Accent

Global accent (like Lumo primary). Default: `--aura-blue`.

```css
html {
  --aura-accent-color-light: var(--aura-green);
  --aura-accent-color-dark: var(--aura-green);
}
```

Scoped accent via CSS classes: `aura-accent-purple`, `aura-accent-red`, etc. Reset with
`aura-accent-color`.

```java
button.addClassNames("aura-accent-purple");
```

### Light / dark schemes

```css
html {
  color-scheme: light dark; /* follow OS preference */
}
```

Flow: `@ColorScheme(ColorScheme.Value.LIGHT_DARK)` or `Page::setColorScheme()`.

Scoped schemes:

- `--aura-content-color-scheme` — App Layout content area
- `--aura-notification-color-scheme` — all Notifications

**Do not** use Lumo's `[theme~="dark"]` selector with Aura.

### Surfaces (elevation)

```java
Div card = new Div();
card.addClassNames("aura-surface", "my-card");
card.getStyle().set("--aura-surface-level", "2");
```

```css
.my-card {
  padding: var(--vaadin-padding-l);
  border-radius: var(--vaadin-radius-l);
}

.accent-card {
  background-color: var(--aura-accent-surface);
}
```

Rules:

- `--aura-surface-level` and `--aura-surface-opacity` only work with `aura-surface` or
  `aura-surface-solid`.
- Surface level is inherited by nested surfaces.
- Use `aura-accent-*` classes to tint accent surfaces.

## Typography

```css
html {
  --aura-font-family: "Your Font", system-ui, sans-serif;
  --aura-base-font-size: 15;
  --aura-base-line-height: 1.4;
}
```

Computed sizes: `--aura-font-size-xs` through `--aura-font-size-xl`.
Weights: `--aura-font-weight-regular` (400), `--aura-font-weight-medium` (500),
`--aura-font-weight-semibold` (600).

No `LumoUtility` — style headings and labels with CSS classes using Aura tokens.

## Spacing and density

```css
html {
  --aura-base-size: 20;
  --aura-base-radius: 4;
}
```

Use `--vaadin-gap-*` and `--vaadin-padding-*` in custom CSS. From Java, use layout APIs
(`setPadding`, `setSpacing`) on `VerticalLayout` / `HorizontalLayout`.

## App Layout

```css
html {
  --aura-app-layout-inset: 0px;
  --aura-app-layout-radius: 8px;
  --aura-app-layout-border-width: 1px;
}
```

Inset auto-zeros below 800px width or 600px height. **Always use units** for zero values (`0px`).

Shell pattern: single `AppLayout` → `SideNav` in drawer → content with padding from theme tokens.

## Component variants (Aura)

Use `addThemeVariants(...)` with `AURA_*` constants:

| Component | Common variants                                                                |
|-----------|--------------------------------------------------------------------------------|
| Button    | `AURA_PRIMARY`, `AURA_TERTIARY`, `AURA_SUCCESS`, `AURA_ERROR`, `AURA_WARNING`  |
| Grid      | `AURA_COMPACT`, `AURA_NO_BORDER`, `AURA_NO_ROW_BORDERS`, `AURA_COLUMN_BORDERS` |

Check component styling docs for full variant lists—not all Lumo variants exist in Aura.

### Styling component internals

```css
vaadin-button {
  --aura-surface-level: 0;
}

::part(input-field) {
  --aura-surface-opacity: 0.25;
}

vaadin-grid::part(header-cell) {
  --aura-surface-level: 0;
}
```

## Styling custom UI

```css
.my-panel {
  background: var(--aura-surface-color);
  border: 1px solid var(--aura-accent-border-color);
  border-radius: var(--vaadin-radius-l);
  padding: var(--vaadin-padding-l);
}

.my-panel-title {
  color: var(--aura-accent-text-color);
  font-weight: var(--aura-font-weight-semibold);
}
```

For colors outside Aura tokens:

```css
.custom {
  background-color: light-dark(white, #1a1a1a);
}
```

## Custom theme recipe

```css
html {
  --aura-background-color-light: #ffffff;
  --aura-background-color-dark: #171717;
  --aura-accent-color-light: var(--aura-blue);
  --aura-accent-color-dark: var(--aura-blue);
  --aura-contrast-level: 1;
  --aura-base-font-size: 15;
  --aura-font-family: var(--aura-font-family-system);
  --aura-base-radius: 4;
  --aura-base-size: 20;
  color-scheme: light dark;
}
```

Explore presets visually with the
[Aura Theme Editor](https://vaadin.com/docs/latest/styling/themes/aura).

## Best practices

1. **Aura only** — never mix `--lumo-*` tokens or `LumoUtility` in an Aura app.
2. **Variants before CSS** — check `AURA_*` variants before writing `::part()` overrides.
3. **Scheme-aware** — customize `-light`/`-dark`; consume un-suffixed properties.
4. **Surface classes** — always pair `aura-surface` with level/opacity overrides.
5. **Test both schemes** — verify custom colors in light and dark.
6. **Contrast level** — prefer adjusting `--aura-contrast-level` over overriding every text color.

## Anti-patterns

1. **Mixing Lumo and Aura** — `--lumo-primary-color` has no effect in Aura; use
   `--aura-accent-color`.
2. **`LumoUtility` with Aura** — utility classes require Lumo; use custom CSS classes instead.
3. **Wrong dark mode** — `[theme~="dark"]` is Lumo-only; Aura uses `color-scheme`.
4. **Overriding read-only properties** — e.g. `--aura-background-color` directly; use
   `-light`/`-dark` suffixed variants.
5. **Surface level without class** — `--aura-surface-level` on a bare `Div` does nothing without
   `aura-surface`.
6. **Unitless zero on App Layout** — `--aura-app-layout-inset: 0` breaks `calc()`; use `0px`.
7. **Hardcoded colors** — breaks scheme switching; use `var(--aura-*)` tokens.

## Related skills

| Skill                  | When                                              |
|------------------------|---------------------------------------------------|
| `theming`              | Choosing between Aura and Lumo, loading themes    |
| `vaadin-design-system` | Component picker (Lumo-oriented; variants differ) |
| `vaadin-layouts`       | Full-height grids, flex sizing                    |
| `views-and-navigation` | Routes, AppLayout, SideNav                        |
| `frontend-design`      | Visual polish, CSS animations                     |
