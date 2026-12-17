# Pickr — API and options

Source: [simonwep/pickr README](https://github.com/simonwep/pickr/blob/master/README.md) and
`types/pickr.d.ts`.

## Options (complete)

```javascript
const pickr = Pickr.create({
  // Selector or HTMLElement replaced by the picker button (unless useAsButton).
  el: '.color-picker',

  // Parent for the pickr app UI.
  container: 'body',

  // 'classic' | 'monolith' | 'nano'
  theme: 'classic',

  // Hide pickr when the user scrolls behind it (nested scroll not supported).
  closeOnScroll: false,

  // Extra class on .pcr-app for custom CSS.
  appClass: 'custom-class',

  // Keep el as the button; do not replace it. Implies body append for popup.
  useAsButton: false,

  // Gap between widget and button (px).
  padding: 8,

  // If true, append after el instead of floating.
  inline: false,

  // Reposition on scroll/resize.
  autoReposition: true,

  // Hue/opacity knob axes: 'v' (both vertical) or 'hv' (opacity horizontal, hue vertical).
  sliders: 'v',

  disabled: false,

  // Lock alpha at 1; remove opacity slider; string outputs omit alpha.
  lockOpacity: false,

  // Decimal places for interaction input strings.
  outputPrecision: 0,

  // true: button/preview wait for Save; false: apply on every change.
  comparison: true,

  // Initial color. Named CSS colors need defaultRepresentation set too.
  default: '#42445a',

  // null disables swatches. Accepts hex(a), rgb(a), hsl(a), hsv(a), cmyk, CSS names.
  swatches: null,

  // HEX | RGBA | HSVA | HSLA | CMYK
  defaultRepresentation: 'HEX',

  // Keep open; hide()/show() still work; Save still fires.
  showAlways: false,

  // KeyboardEvent key or code; default Escape.
  closeWithKey: 'Escape',

  // top|left|bottom|right + optional -start|-middle|-end (nanopop).
  // Clipping flips automatically.
  position: 'bottom-middle',

  // Scroll-wheel number editing in the input (Ctrl = steps of 5).
  adjustableNumbers: true,

  components: {
    // Forced true if preview, opacity, or hue is true.
    palette: true,
    preview: true,
    opacity: true,
    hue: true,
    interaction: {
      hex: false,
      rgba: false,
      hsla: false,
      hsva: false,
      cmyk: false,
      input: false,
      cancel: false, // reset + close
      clear: false,  // clear, keep open
      save: false,
    },
  },

  i18n: {
    'ui:dialog': 'color picker dialog',
    'btn:toggle': 'toggle color picker dialog',
    'btn:swatch': 'color swatch',
    'btn:last-color': 'use previous color',
    'btn:save': 'Save',
    'btn:cancel': 'Cancel',
    'btn:clear': 'Clear',
    'aria:btn:save': 'save and close',
    'aria:btn:cancel': 'cancel and close',
    'aria:btn:clear': 'clear and close',
    'aria:input': 'color input field',
    'aria:palette': 'color selection area',
    'aria:hue': 'hue selection slider',
    'aria:opacity': 'selection slider',
  },
});
```

### Shadow DOM `el` selector

Use `>>` to pierce shadow roots:

```javascript
el: '.entry >> .innr .another >> .pickr'
```

Or pass the target `HTMLElement` directly.

## Events

| Event | Description | Arguments |
|-------|-------------|-----------|
| `init` | Ready | `PickrInstance` |
| `hide` | Closed | `PickrInstance` |
| `show` | Opened | `HSVaColor`, `PickrInstance` |
| `save` | Save/clear (`null` on clear) | `HSVaColor \| null`, `PickrInstance` |
| `clear` | Cleared | `PickrInstance` |
| `change` | Color changed (also on swatch) | `HSVaColor`, `source`, `PickrInstance` |
| `changestop` | Interaction ended | `source`, `PickrInstance` |
| `cancel` | Cancel → previous | `PickrInstance` |
| `swatchselect` | Swatch clicked | `HSVaColor`, `PickrInstance` |

`source`: `slider` | `input` | `swatch`.

```javascript
pickr
  .on('init', (instance) => {})
  .on('save', (color, instance) => {})
  .on('change', (color, source, instance) => {})
  .off('change', handler);
```

## Instance methods

| Method | Behavior |
|--------|----------|
| `setHSVA(h, s, v, a, silent?)` | Set HSVA; returns acceptance boolean |
| `setColor(str \| null, silent?)` | Parse color / name; `null` clears |
| `on` / `off` | Event listeners; chainable |
| `show` / `hide` | Open / close |
| `disable` / `enable` | Toggle; toggles `disabled` class |
| `isOpen()` | Open state |
| `getRoot()` | DOM tree object (e.g. `interaction.result`) |
| `getColor()` | Current (draft) `HSVaColor` |
| `getSelectedColor()` | Applied color |
| `destroy()` | Tear down behavior |
| `destroyAndRemove()` | Tear down + remove button/DOM |
| `setColorRepresentation(type)` | `HEX`/`HEXA`, `RGBA`, `HSVA`, `HSLA`, `CMYK` |
| `getColorRepresentation()` | Current representation string |
| `applyColor(silent?)` | Same as Save; `silent` skips save event |
| `addSwatch(color)` / `removeSwatch(index)` | Palette mutation |

If `silent` is true on set methods, the button color is not updated.

## HSVaColor

```javascript
hsva.toHSVA(); // array + .toString(precision?)
hsva.toHSLA();
hsva.toRGBA();
hsva.toHEXA();
hsva.toCMYK();
hsva.clone();
```

## Static API

**Pickr**

- `Pickr.create(options)` → instance
- `Pickr.version`
- `Pickr.I18N_DEFAULTS`
- `Pickr.DEFAULT_OPTIONS` — mutate nested props only; do not replace the object

**Pickr.utils** (unstable — prefer app-level helpers)

- `once` / `on` / `off`
- `createElementFromString`
- `eventPath`
- `createFromTemplate`
- `resolveElement` (supports `>>>` shadow selector)
- `adjustableInputNumbers`

## FAQ

| Question | Answer |
|----------|--------|
| Multiple instances by CSS selector? | No — keep your own refs; create elements and pass as `el`. |
| Form binding? | `useAsButton: true` on the input; update value on `save`/`change`. |
| Change options after mount? | Destroy and recreate. |
