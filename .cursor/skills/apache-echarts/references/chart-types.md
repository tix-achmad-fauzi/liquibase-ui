# Apache ECharts — chart types reference

Handbook
sections: [Basic Bar](https://echarts.apache.org/handbook/en/how-to/chart-types/bar/basic-bar/), [Basic Line](https://echarts.apache.org/handbook/en/how-to/chart-types/line/basic-line/), [Basic Pie](https://echarts.apache.org/handbook/en/how-to/chart-types/pie/basic-pie/).

## Bar (`type: 'bar'`)

**Single series** — category on `xAxis`, numeric auto-range on `yAxis`:

```javascript
const option = {
  xAxis: { data: ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'] },
  yAxis: {},
  series: [{ type: 'bar', data: [23, 24, 18, 25, 27, 28, 25] }],
};
```

**Multiple series** — add another object to `series` with the same `type: 'bar'`.

**Styling** — `series[].itemStyle`: `color`, `borderColor`, `borderWidth`, `opacity`, `shadowBlur`,
`shadowColor`, `shadowOffsetX`, `shadowOffsetY`. Per-item override: data entry as
`{ value: 43, itemStyle: { color: '#91cc75' } }`.

**Sizing and gaps**

- `barWidth`: number (px) or percent string (e.g. `'20%'` of category width).
- `barMaxWidth`, `barMinHeight`: limits for readability.
- `barGap`: gap between bars in the **same** category (percent of bar width).
- `barCategoryGap`: gap **between** categories. On the last bar series in a shared grid, these apply
  consistently.

**Background track** (v4.7+): `showBackground: true`,
`backgroundStyle: { color: 'rgba(220, 220, 220, 0.8)' }`.

**Explicit axis types**

```javascript
xAxis: { type: 'category', data: ['Mon', 'Tue', ...] },
yAxis: { type: 'value' },
```

## Line (`type: 'line'`)

**Category + value** (same idea as bar; axis types can be omitted when defaults apply):

```javascript
const option = {
  xAxis: { type: 'category', data: ['A', 'B', 'C'] },
  yAxis: { type: 'value' },
  series: [{ type: 'line', data: [120, 200, 150] }],
};
```

**Continuous x** — use `[x, y]` pairs in `series.data` with default value axes:

```javascript
series: [{
  type: 'line',
  data: [[20, 120], [50, 200], [40, 50]],
}],
```

**Line style** — `lineStyle`: `color`, `width`, `type` (`'solid'`, `'dashed'`, …). Legacy examples
may nest under `lineStyle.normal`; prefer flat `lineStyle` in newer code.

**Points** — `itemStyle` for markers; `label.show: true` to show values; `emphasis.label` for
hover-only labels.

**Missing values** — use `'-'` in `data` to break the line (not the same as `0`).

## Pie (`type: 'pie'`)

No `xAxis` / `yAxis`. Data is `{ value, name }[]`; values are **not** required to be percentages —
ECharts computes proportions.

```javascript
const option = {
  series: [{
    type: 'pie',
    data: [
      { value: 335, name: 'Direct Visit' },
      { value: 234, name: 'Union Ad' },
      { value: 1548, name: 'Search Engine' },
    ],
  }],
};
```

**Radius** — `radius: '50%'` or pixel string; donut: `radius: ['40%', '70%']`.

**Center** — `center: ['50%', '60%']` (percent or px).

**Zero sum** — default draws equal slices when all values are 0; set `stillShowZeroSum: false` to
hide. Combine with `label.show: false` if labels should not appear.

**Tooltip** — e.g. `tooltip: { trigger: 'item', formatter: '{a} <br/>{b} : {c} ({d}%)' }`.

## Scatter (`type: 'scatter'`)

Typically two **value** axes; each `series.data` item is `[x, y]` or
`{ value: [x, y], name: '...' }`.

```javascript
const option = {
  xAxis: {},
  yAxis: {},
  series: [{
    type: 'scatter',
    symbolSize: 12,
    data: [
      [10, 20],
      [15, 30],
      [25, 15],
    ],
  }],
};
```

Use `symbol`, `symbolSize` (number or callback), and `itemStyle` for appearance. Bubble charts often
map a third dimension to `symbolSize`.

## Dataset (works across cartesian types)

Define `dataset.source` then bind with `series.encode` or rely on default column mapping.

```javascript
const option = {
  legend: {},
  tooltip: {},
  dataset: {
    source: [
      ['score', 'amount', 'product'],
      [89.3, 58212, 'Matcha Latte'],
      [57.1, 78254, 'Milk Tea'],
      [74.4, 41032, 'Cheese Cocoa'],
    ],
  },
  xAxis: { type: 'category' },
  yAxis: {},
  series: [{ type: 'bar' }, { type: 'bar' }],
};
```

For transforms (filter, sort),
see [Dataset handbook](https://echarts.apache.org/handbook/en/concepts/dataset/).

## Further reading

- [Option — series](https://echarts.apache.org/option.html#series)
- Examples gallery
  on [echarts.apache.org/examples](https://echarts.apache.org/examples/en/index.html)
