---
name: pickr
description: >-
  Integrates @simonwep/pickr — a zero-dependency, multi-theme color picker (classic,
  monolith, nano) with HSVA/RGBA/HEXA/HSLA/CMYK, opacity, swatches, and i18n. Use when
  adding a color picker, palette, swatches, alpha/opacity control, theme color selection,
  or wrapping Pickr in web apps (plain HTML, npm, Vaadin Flow, React adapters).
metadata:
  version: "1.0.0"
  domain: ui
  triggers: pickr, @simonwep/pickr, color picker, colour picker, swatches, HSVaColor, lockOpacity, useAsButton, classic theme, monolith theme, nano theme
  role: specialist
  scope: implementation
  output-format: code
---

# Pickr (@simonwep/pickr)

Flat, hackable color picker. No dependencies. Themes: `classic`, `monolith`, `nano`.
Upstream: [simonwep/pickr](https://github.com/simonwep/pickr) · Demo:
[simonwep.github.io/pickr](https://simonwep.github.io/pickr/).

**Status:** Feature set is frozen (security/bugfixes only). Prefer framework-native pickers for
brand-new greenfield widgets when full control matters; use Pickr when you need a battle-tested
popup picker quickly.

As of `v1.10.0` there is no ES5 build — transpile the dependency if you must support old browsers.

## Installation

| Method | Usage |
|--------|--------|
| npm | `npm install @simonwep/pickr` (current: `1.10.x`) |
| yarn | `yarn add @simonwep/pickr` |
| CDN | jsDelivr theme CSS + `pickr.min.js` / `pickr.min.mjs` |

**npm (pick one theme CSS + the JS module):**

```js
import '@simonwep/pickr/dist/themes/classic.min.css';  // or monolith / nano
import Pickr from '@simonwep/pickr';
```

**CDN:** load theme CSS **before** the script. Do not use `defer` on the script tag.

```html
<link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/@simonwep/pickr/dist/themes/classic.min.css"/>
<script src="https://cdn.jsdelivr.net/npm/@simonwep/pickr/dist/pickr.min.js"></script>
```

## Core workflow

1. **Mount target** — Provide `el` (selector or `HTMLElement`). By default Pickr **replaces** it
   with the picker button (`useAsButton: false`).
2. **Create** — Prefer `Pickr.create(options)` over `new Pickr(options)`.
3. **Events** — Bind with `on` / `off` (`save`, `change`, `clear`, …).
4. **Read/write** — `getColor()` / `getSelectedColor()` → `HSVaColor`; `setColor(str)` /
   `setHSVA(...)`; `applyColor()`.
5. **Teardown** — `destroy()` or `destroyAndRemove()` when removing the UI.

## Minimal example

```javascript
const pickr = Pickr.create({
  el: '.color-picker',
  theme: 'classic', // 'monolith' | 'nano'
  default: '#42445a',
  swatches: [
    'rgba(244, 67, 54, 1)',
    'rgba(33, 150, 243, 0.75)',
    'rgba(76, 175, 80, 0.8)',
  ],
  components: {
    preview: true,
    opacity: true,
    hue: true,
    interaction: {
      hex: true,
      rgba: true,
      input: true,
      clear: true,
      save: true,
    },
  },
});

pickr.on('save', (color, instance) => {
  if (!color) return; // cleared
  const hex = color.toHEXA().toString();
  const rgba = color.toRGBA().toString(0);
  // persist hex / rgba
});
```

## Themes

| Theme | Notes |
|-------|--------|
| `classic` | Default full UI |
| `monolith` | Compact |
| `nano` | Smallest; uses CSS grid (no old browsers) |

Import the matching CSS from `dist/themes/<theme>.min.css`.

## Events (cheat sheet)

| Event | When | Callback args |
|-------|------|----------------|
| `init` | Ready | `instance` |
| `show` / `hide` | Opened / closed | `color?, instance` / `instance` |
| `save` | Save or clear | `color \| null`, `instance` |
| `clear` | Cleared | `instance` |
| `change` | Color changed (unsaved) | `color`, `source`, `instance` |
| `changestop` | User stopped dragging/editing | `source`, `instance` |
| `cancel` | Cancel → previous color | `instance` |
| `swatchselect` | Swatch clicked | `color`, `instance` |

`source` is `slider` | `input` | `swatch`.

## HSVaColor

Default internal model is HSVA. Convert with:

- `toHSVA()` / `toHSLA()` / `toRGBA()` / `toHEXA()` / `toCMYK()` → arrays with `.toString(precision?)`
- `clone()`

```javascript
const c = pickr.getColor();
c.toRGBA();              // [r, g, b, a]
c.toRGBA().toString();   // full precision
c.toRGBA().toString(3);  // 3 decimal places
c.toHEXA().toString();   // e.g. #RRGGBBAA
```

## Key options

| Option | Role |
|--------|------|
| `el` | Selector / element (supports `>>` shadow-DOM piercing) |
| `theme` | `classic` \| `monolith` \| `nano` |
| `default` | Initial color string |
| `swatches` | Quick-select palette, or `null` |
| `useAsButton` | Keep `el` as the button (forms / custom UI) |
| `inline` | Embed instead of floating popup |
| `comparison` | `true` = wait for Save; `false` = apply on every change |
| `lockOpacity` | Force alpha = 1; hide opacity slider |
| `defaultRepresentation` | `HEX` \| `RGBA` \| `HSVA` \| `HSLA` \| `CMYK` |
| `position` | e.g. `bottom-middle`, `top-start` |
| `components` | Palette / preview / opacity / hue + interaction buttons |
| `i18n` | UI strings + aria labels |

Full option list, methods, and static APIs:
[references/api-and-options.md](references/api-and-options.md).

## Common patterns

**Form input (`useAsButton`):**

```javascript
const input = document.querySelector('#brand-color');
const pickr = Pickr.create({
  el: input,
  theme: 'nano',
  useAsButton: true,
  default: input.value || '#42445a',
  components: { preview: true, opacity: true, hue: true, interaction: { input: true, save: true } },
});
pickr.on('save', (color) => {
  input.value = color ? color.toHEXA().toString() : '';
  pickr.hide();
});
```

**Multiple pickers:** keep your own instance refs; Pickr is **not** a web component — you cannot
look up instances by class/id. Prefer `document.createElement` + pass the element as `el`.

**Options after mount:** not supported — `destroyAndRemove()` then recreate.

**Enter to save/close:** see [references/examples.md](references/examples.md).

## Vaadin / Farinix notes

Pickr is plain JS (not a custom element). In Vaadin Flow:

1. Add `@NpmPackage(value = "@simonwep/pickr", version = "1.10.1")` and import theme + module via
   `@JsModule` / frontend entry (or a thin adapter under `src/main/frontend/`).
2. Mount with `element.executeJs(...)` calling `Pickr.create({ el: this, useAsButton: true, ... })`,
   or wrap in a small custom element / `ReactAdapterComponent` if using React.
3. Bridge `save` / `change` to the server with `CustomEvent` + `@DomEvent` / state sync.
4. For wrapper patterns, also load `.claude/skills/third-party-components/SKILL.md` (or
   `.cursor/skills/third-party-components/SKILL.md`).

**MUST** call `destroy()` / `destroyAndRemove()` when the Flow component detaches to avoid leaks.

## Constraints

- **MUST** import exactly one theme CSS matching `theme`.
- **MUST** track instances yourself (no registry).
- **MUST** destroy before re-init when options change.
- **SHOULD** use `useAsButton: true` for form fields and custom trigger buttons.
- **SHOULD** handle `save` with `null` color (clear).
- **SHOULD NOT** expect runtime option mutation without remount.

## Documentation map

| Topic | File |
|-------|------|
| Full options, events, methods, utils | [references/api-and-options.md](references/api-and-options.md) |
| Form, Enter-to-save, swatch batch helpers | [references/examples.md](references/examples.md) |

## Official references

- [README](https://github.com/simonwep/pickr/blob/master/README.md)
- [EXAMPLES.md](https://github.com/simonwep/pickr/blob/master/EXAMPLES.md)
- [npm @simonwep/pickr](https://www.npmjs.com/package/@simonwep/pickr)
