# Pickr — examples

Upstream: [EXAMPLES.md](https://github.com/simonwep/pickr/blob/master/EXAMPLES.md).

## Enter saves and closes

```javascript
pickr.on('init', (instance) => {
  const { result } = instance.getRoot().interaction;

  result.addEventListener(
    'keydown',
    (e) => {
      if (e.key === 'Enter') {
        instance.applyColor();
        instance.hide();
      }
    },
    { capture: true },
  );
});
```

## Batch get/set swatches

Upstream notes that extending the prototype is usually discouraged, but acceptable here because
Pickr's feature set is frozen:

```javascript
Pickr.prototype.getSwatches = function () {
  return this._swatchColors.reduce((arr, swatch) => {
    arr.push(swatch.color.toRGBA().toString(0));
    return arr;
  }, []);
};

Pickr.prototype.setSwatches = function (swatches) {
  if (!swatches.length) return;
  for (let i = this._swatchColors.length - 1; i > -1; i--) {
    this.removeSwatch(i);
  }
  swatches.forEach((swatch) => this.addSwatch(swatch));
};
```

Prefer instance helpers in app code if you can avoid prototype mutation:

```javascript
function setSwatches(pickr, colors) {
  // removeSwatch while iterating from the end
  let i = 0;
  while (pickr.removeSwatch(0) && i++ < 256) {
    /* drain */
  }
  colors.forEach((c) => pickr.addSwatch(c));
}
```

## Form field with live preview

```javascript
const input = document.querySelector('#accent');
const preview = document.querySelector('#accent-preview');

const pickr = Pickr.create({
  el: input,
  theme: 'monolith',
  useAsButton: true,
  default: input.value || '#1976d2',
  comparison: false, // apply as user drags
  components: {
    preview: true,
    opacity: false,
    hue: true,
    interaction: { hex: true, input: true, save: true, clear: true },
  },
});

function paint(color) {
  const hex = color ? color.toHEXA().toString() : '';
  input.value = hex;
  preview.style.background = hex || 'transparent';
}

pickr.on('change', (color) => paint(color));
pickr.on('save', (color) => {
  paint(color);
  pickr.hide();
});
pickr.on('clear', () => paint(null));
```

## Programmatic create for N swatches UI

```javascript
function mountPicker(host, initial) {
  const el = document.createElement('button');
  el.type = 'button';
  el.className = 'color-picker-btn';
  host.appendChild(el);

  return Pickr.create({
    el,
    theme: 'nano',
    default: initial,
    swatches: ['#f44336', '#2196f3', '#4caf50', '#ffeb3b'],
    components: {
      preview: true,
      opacity: true,
      hue: true,
      interaction: { input: true, save: true },
    },
  });
}

const instances = rows.map((row) => mountPicker(row.cell, row.color));
// later: instances.forEach((p) => p.destroyAndRemove());
```

## Inline always-visible picker

```javascript
Pickr.create({
  el: '#inline-picker',
  theme: 'classic',
  inline: true,
  showAlways: true,
  default: '#ff9800',
  components: {
    preview: true,
    opacity: true,
    hue: true,
    interaction: { rgba: true, input: true, save: true },
  },
});
```

## i18n (Indonesian example)

```javascript
Pickr.create({
  el: '.color-picker',
  theme: 'classic',
  i18n: {
    'ui:dialog': 'dialog pemilih warna',
    'btn:toggle': 'buka/tutup pemilih warna',
    'btn:swatch': 'sampel warna',
    'btn:last-color': 'gunakan warna sebelumnya',
    'btn:save': 'Simpan',
    'btn:cancel': 'Batal',
    'btn:clear': 'Hapus',
    'aria:btn:save': 'simpan dan tutup',
    'aria:btn:cancel': 'batal dan tutup',
    'aria:btn:clear': 'hapus dan tutup',
    'aria:input': 'bidang input warna',
    'aria:palette': 'area pemilihan warna',
    'aria:hue': 'slider hue',
    'aria:opacity': 'slider opacity',
  },
});
```
