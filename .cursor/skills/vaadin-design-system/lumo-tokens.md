# Lumo design tokens

Lumo is the default Vaadin theme. Styling is driven by **CSS custom properties** on the root and
optional **`[theme~="dark"]`** for the document theme attribute. The **Aura** theme uses a different
variable set; this file is **Lumo-only**.

**Docs:
** [Lumo color](https://vaadin.com/docs/latest/styling/lumo/lumo-style-properties/color), [typography](https://vaadin.com/docs/latest/styling/lumo/lumo-style-properties/typography), [size & space](https://vaadin.com/docs/latest/styling/lumo/lumo-style-properties/size-space), [shape](https://vaadin.com/docs/latest/styling/lumo/lumo-style-properties/shape), [elevation](https://vaadin.com/docs/latest/styling/lumo/lumo-style-properties/elevation), [interaction](https://vaadin.com/docs/latest/styling/lumo/lumo-style-properties/interaction).

---

## How to apply tokens

**Light (global):**

```css
html {
  --lumo-primary-color: #0066cc;
}
```

**Dark (theme attribute on document):** only reliable when the app uses `ColorScheme` / `theme` the
way the docs describe — prefer **`light-dark()`** when you need all scheme modes.

```css
[theme~="dark"] {
  --lumo-primary-color: #88c0ff;
}
```

**Light + dark in one place:**

```css
html {
  --lumo-primary-color: light-dark(#0066cc, #88c0ff);
}
```

**Notes (from Vaadin docs):**

- `light-dark()` is recommended when using **system** color schemes that rely on the CSS
  `color-scheme` property instead of the `theme` attribute alone.
- If you set a border radius to **zero**, use **`0px`** (with unit), not bare `0`, to avoid invalid
  `calc()` in some cases.
- `--lumo-border-radius` is **deprecated**; use `--lumo-border-radius-m` (or s/l as appropriate).

**Compact UI:** the Lumo **compact preset** reduces font size, spacing, and control sizes (
see [Themes — Lumo](https://vaadin.com/docs/latest/styling/themes/lumo)).

---

## Color — base and grayscale

| Token                                        | Typical use                                                            |
|----------------------------------------------|------------------------------------------------------------------------|
| `--lumo-base-color`                          | Main app background                                                    |
| `--lumo-contrast-5pct`                       | Subtle button/toolbar background                                       |
| `--lumo-contrast-10pct`                      | Input field background                                                 |
| `--lumo-contrast-20pct`                      | Divider / hairline                                                     |
| `--lumo-contrast-30pct`                      | Disabled look                                                          |
| `--lumo-contrast-40pct`                      | —                                                                      |
| `--lumo-contrast-50pct`                      | Tertiary text (with care)                                              |
| `--lumo-contrast-60pct`                      | Icons                                                                  |
| `--lumo-contrast-70pct`                      | Secondary text                                                         |
| `--lumo-contrast-80pct`                      | —                                                                      |
| `--lumo-contrast-90pct`                      | Body text                                                              |
| `--lumo-contrast-100pct` / `--lumo-contrast` | High emphasis / heading text (see docs for exact name in your version) |

## Color — primary

| Token                           | Typical use                              |
|---------------------------------|------------------------------------------|
| `--lumo-primary-color-10pct`    | Subtle fill (e.g. badge)                 |
| `--lumo-primary-color-50pct`    | Focus ring tone                          |
| `--lumo-primary-color`          | Primary button fill                      |
| `--lumo-primary-text-color`     | Text on light surfaces / secondary style |
| `--lumo-primary-contrast-color` | Text/icons **on** primary background     |

## Color — semantic: error, warning, success

**Error (destructive, validation, danger buttons):**

- `--lumo-error-color-10pct`, `--lumo-error-color-50pct`, `--lumo-error-color`,
  `--lumo-error-text-color`, `--lumo-error-contrast-color`

**Warning:**

- `--lumo-warning-color-10pct`, `--lumo-warning-color`, `--lumo-warning-text-color`,
  `--lumo-warning-contrast-color`

**Success:**

- `--lumo-success-color-10pct`, `--lumo-success-color-50pct`, `--lumo-success-color`,
  `--lumo-success-text-color`, `--lumo-success-contrast-color`

## Color — text (on base)

| Token                         | Contrast target (per docs)                 |
|-------------------------------|--------------------------------------------|
| `--lumo-header-text-color`    | Titles / headings                          |
| `--lumo-body-text-color`      | Primary body (strong contrast)             |
| `--lumo-secondary-text-color` | Secondary                                  |
| `--lumo-tertiary-text-color`  | De-emphasized; not for essential text only |
| `--lumo-disabled-text-color`  | Disabled                                   |

---

## Typography

**Font family**

- `--lumo-font-family` — system UI stack (Segoe UI, Roboto, San Francisco, fallbacks per OS)

**Font size** (M = default body/UI)

- `--lumo-font-size-xxs` — tiny badges
- `--lumo-font-size-xs` — help, validation, small badges
- `--lumo-font-size-s` — labels
- `--lumo-font-size-m` — body / UI (default)
- `--lumo-font-size-l` … `--lumo-font-size-xxxl` — larger headings (exact mapping on docs page)

**Line height**

- `--lumo-line-height-xs`, `--lumo-line-height-s`, `--lumo-line-height-m` (default for most)

---

## Size and spacing

**Control / row heights**

- `--lumo-size-xs`, `--lumo-size-s`, `--lumo-size-m` (default for inputs, buttons, grid row),
  `--lumo-size-l`, `--lumo-size-xl` (e.g. grid header min height)

**Icon size (EM-relative)**

- `--lumo-icon-size-s`, `--lumo-icon-size-m` (default), `--lumo-icon-size-l`

**Space (outer margins, gaps inside layouts, padding)**

- `--lumo-space-xs` … `--lumo-space-xl` (use consistently for vertical rhythm)

---

## Shape (border radius)

- `--lumo-border-radius-s` — small controls (e.g. checkbox) — avoid “pill” if value too large
- `--lumo-border-radius-m` — default controls (inputs, buttons)
- `--lumo-border-radius-l` — large containers (cards, dialogs)

---

## Elevation and interaction (summary)

Lumo also defines **shadow** and **input hover/focus** custom properties (see **Elevation** and *
*Interaction** subpages under [Lumo style properties](https://vaadin.com/docs/latest/styling/lumo)).
When customizing focus, keep **visible** focus for keyboard users.

---

## Java-friendly utilities

For ad hoc styling in Java without a CSS file, use **Lumo utility classes** and `LumoUtility`
constants (with `Lumo.UTILITY_STYLESHEET` loaded per project setup). This complements tokens; prefer
**tokens** for brand-wide color and **utilities** for one-off padding/background in layout code.

**Tailwind** behind feature flag is **not** combinable with Lumo utility classes for the same
scope — pick one strategy per app.

---

## Cross-reference to Figma

Figma “color styles” in the official Vaadin library are intended to align with Lumo **roles** (
primary, error, success, contrast levels). When in doubt, match **semantic role** in Figma to the
same **semantic** token above, not to one-off hex from screenshots.
See [figma-mapping.md](figma-mapping.md).
