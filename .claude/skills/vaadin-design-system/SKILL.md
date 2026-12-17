---
name: vaadin-design-system
description: >-
  Guides design and implementation of Vaadin applications using the Vaadin Design System (Lumo,
  components, layouts, themes, and Figma alignment). Use when building or designing Vaadin Flow
  views, screens, or components; when the user mentions Vaadin, Lumo, AppLayout, Grid, FormLayout,
  or the Vaadin Figma library; when choosing components for forms, data tables, navigation, dialogs,
  or dashboards; or when applying design tokens, utility classes, or accessibility for Vaadin UI.
---

# Vaadin Design System

Default stack: **Vaadin Flow (Java)** + **Lumo theme**. Prefer official components over raw HTML
unless a gap requires `Html` or Element API.

## Quick component picker (by intent)

| User goal                                  | Start with                                  |
|--------------------------------------------|---------------------------------------------|
| App chrome: header, drawer, main area      | `AppLayout` + `SideNav` or `Drawer` content |
| Single-column stack of blocks              | `VerticalLayout`                            |
| Row of actions or filters                  | `HorizontalLayout`                          |
| Responsive labeled form                    | `FormLayout` + field components             |
| Tabular data, sort, columns                | `Grid` (hierarchy: `TreeGrid`)              |
| Inline edit in table                       | `GridPro`                                   |
| Pick one value from many (searchable)      | `ComboBox`                                  |
| Pick one from short list (overlay)         | `Select`                                    |
| Pick one or many from list (no type-ahead) | `ListBox` / multi-select patterns           |
| Boolean                                    | `Checkbox` or `RadioButton` (group)         |
| Date only / date + time                    | `DatePicker` / `DateTimePicker`             |
| Long text                                  | `TextArea`                                  |
| File upload                                | `Upload`                                    |
| Confirm destructive or irreversible action | `ConfirmDialog`                             |
| Transient feedback                         | `Notification`                              |
| Modal task or form                         | `Dialog`                                    |
| Anchored extra content                     | `Popover` or `Tooltip`                      |
| Chat-style thread                          | `MessageList` + `MessageInput`              |

For a full catalog with variants and snippets, see [components.md](components.md).

## Core layout shell

1. **Root layout:** `AppLayout` with `@Layout` (Flow). Do not nest `AppLayout` inside another
   `AppLayout`.
2. **Primary nav:** `SideNav` with `SideNavItem` entries in the drawer; optional `DrawerToggle` in
   navbar when the drawer collapses.
3. **View body:** `VerticalLayout` or `HorizontalLayout` with spacing and padding via theme or
   `LumoUtility` (see [lumo-tokens.md](lumo-tokens.md)).
4. **Full-height grid:** Set `AppLayout` and ancestors to **100% height** so `Grid` scrolls inside
   the content area (see [layout-patterns.md](layout-patterns.md)).

```java

@Layout
public class MainLayout extends AppLayout {

  public MainLayout() {
    SideNav nav = new SideNav();
    nav.addItem(new SideNavItem("Dashboard", DashboardView.class));
    addToDrawer(nav);
    setPrimarySection(Section.DRAWER);
  }
}
```

## Buttons: variants and placement

- **Variants (theme):** `primary` (main action), default/secondary, `tertiary` (low emphasis),
  `tertiary-inline` (minimal), `error` / `success` for semantic actions.
- **Labels:** Verb + object ("Save changes"), not "OK". Use "…" when more steps follow (e.g. open
  confirm flow).
- **Forms:** primary action **first**, left-aligned under the form.
- **Dialogs:** primary action **last**, **right**-aligned; destructive actions **left** in dialog
  footers.
- **Icon-only:** set `aria-label` (and often `Tooltip` with description).

```java
Button save = new Button("Save", e -> { /* ... */ });
save.

addThemeVariants(ButtonVariant.LUMO_PRIMARY);

Button del = new Button("Delete", e -> { /* ... */ });
del.

addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
```

## Theme variants on components

Many components use `addThemeNames(...)` or string variants, e.g. `compact`, `small`, `badge`,
`contrast`, `success`. **Badge** often uses: `new Span("Label");` then
`getElement().getThemeList().add("badge success")` (or `error`, `contrast`).

Check the component’s “Styling” page in the Vaadin docs for the exact variant names for the current
version.

## Lumo tokens (quick reference)

Global customization uses CSS custom properties on `html` or `[theme~="dark"]`. Prefer *
*`light-dark(light, dark)`** when supporting both `ColorScheme` and `theme` attribute modes.

| Concern                        | Example properties                                                                                             |
|--------------------------------|----------------------------------------------------------------------------------------------------------------|
| Brand                          | `--lumo-primary-color`, `--lumo-primary-text-color`                                                            |
| Surfaces                       | `--lumo-base-color`, `--lumo-contrast-5pct` … `--lumo-contrast-10pct` (inputs)                                 |
| Text                           | `--lumo-header-text-color`, `--lumo-body-text-color`, `--lumo-secondary-text-color`                            |
| Semantic                       | `--lumo-error-color`, `--lumo-success-color`, `--lumo-warning-color`                                           |
| Type                           | `--lumo-font-size-m` (default UI), `--lumo-font-size-s` (labels)                                               |
| Touch targets / control height | `--lumo-size-m` (default button/field)                                                                         |
| Gaps / padding                 | `--lumo-space-m` / `--lumo-space-l` in CSS; in Java: layout `setSpacing`/`setPadding` + theme or `LumoUtility` |
| Corners                        | `--lumo-border-radius-m` (most controls; avoid deprecated `--lumo-border-radius`)                              |

Details and full lists: [lumo-tokens.md](lumo-tokens.md).

## Utility classes (Lumo)

- Import `Lumo.UTILITY_STYLESHEET` with `@StyleSheet` on `AppShell` / `AppShellConfigurator` (see
  Vaadin 25+ docs: do not load utilities via `theme.json` alone).
- In Java: `element.addClassNames(LumoUtility.Padding.MEDIUM, LumoUtility.Background.CONTRAST_5);`
- **Tailwind** is optional behind feature flag `com.vaadin.experimental.tailwindCss=true`; **Lumo
  utilities and Tailwind are mutually exclusive** — pick one.

## Accessibility (WCAG 2.1 AA target)

- Use component **label** APIs (`setLabel`, `setAriaLabel`, `setPlaceholder` sparingly for hints not
  labels).
- **Icon-only** controls: `aria-label` + `Tooltip` when helpful.
- **Grid:** ensure column headers and cell content are perceivable; use appropriate renderers for
  non-text content.
- **Focus:** do not remove focus rings; prefer theme alignment over `outline: none` without a
  replacement.
- **Disabled buttons:** default non-focusable disabled buttons can hide actions from screen readers;
  use `accessibleDisabledButtons` feature flag if tooltips on disabled need focus.

## Figma and handoff

Official libraries mirror **Lumo**-styled components. When translating frames to code, map frames to
`AppLayout` regions and named instances to Flow classes — see [figma-mapping.md](figma-mapping.md).

## Additional resources (read when needed)

| File                                     | Purpose                                                |
|------------------------------------------|--------------------------------------------------------|
| [components.md](components.md)           | Component catalog by category, variants, Java snippets |
| [lumo-tokens.md](lumo-tokens.md)         | Lumo CSS variables and customization                   |
| [layout-patterns.md](layout-patterns.md) | App shell, grid views, forms, master–detail, dialogs   |
| [figma-mapping.md](figma-mapping.md)     | Figma file, naming, mapping to Flow                    |

## Official documentation

- [Vaadin Design System](https://vaadin.com/design-system) — overview, themes, Figma, tooling
- [Components (latest)](https://vaadin.com/docs/latest/components) — per-component API and **Styling
  ** tabs
- [Designing Apps](https://vaadin.com/docs/latest/designing-apps) — user-centered product guidance
- [Lumo style properties](https://vaadin.com/docs/latest/styling/lumo) — token reference index

## Version note

This skill describes patterns aligned with **Vaadin 25 / latest** docs. Verify enum names and
feature flags in the user’s `vaadin.version` and docs for their exact version.
