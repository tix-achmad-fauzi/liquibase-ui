---
name: apache-echarts
description: >-
  Implements interactive charts with Apache ECharts (bar, line, pie, scatter, and more).
  Use when the user asks to add a chart, visualize data, use ECharts, create bar/line/pie
  charts, add analytics dashboards, or integrate ECharts in web apps (plain HTML, npm,
  React, Vaadin client views).
---

# Apache ECharts

Declarative charting: initialize on a sized DOM node, pass an **option** object, update with
`setOption`. Official handbook: [Get Started](https://echarts.apache.org/handbook/en/get-started/).

## Installation

| Method      | Command / usage                                                                                          |
|-------------|----------------------------------------------------------------------------------------------------------|
| npm         | `npm install echarts`                                                                                    |
| CDN         | e.g. jsDelivr `dist/echarts.js` from [npm echarts package](https://www.jsdelivr.com/package/npm/echarts) |
| Full bundle | `import * as echarts from 'echarts'`                                                                     |

See [Import ECharts](https://echarts.apache.org/handbook/en/basics/import/) for tree-shakeable
imports.

## Core workflow

1. **DOM** — Container with explicit **width** and **height** (CSS or inline).
2. **Init** — `const chart = echarts.init(domElement, theme?, opts?)`.
3. **Configure** — `chart.setOption(option)`; default behavior **merges** with previous option.
4. **Lifecycle** — On container resize: `chart.resize()`. On teardown: `chart.dispose()`.

## Option building blocks

| Key                          | Role                                                       |
|------------------------------|------------------------------------------------------------|
| `title`, `tooltip`, `legend` | Chrome and interaction hints                               |
| `grid`                       | Cartesian plot area                                        |
| `xAxis`, `yAxis`             | Axes (`type`: `category`, `value`, `time`, `log`)          |
| `series`                     | One or more chart layers (`type`: `bar`, `line`, `pie`, …) |
| `dataset`                    | Tabular data + transforms, decoupled from series           |
| `dataZoom`, `visualMap`      | Zoom and visual encoding                                   |

**Minimal bar chart** (
matches [handbook example](https://echarts.apache.org/handbook/en/get-started/)):

```javascript
const option = {
  title: {text: 'ECharts Getting Started Example'},
  tooltip: {},
  legend: {data: ['sales']},
  xAxis: {data: ['Shirts', 'Cardigans', 'Chiffons', 'Pants', 'Heels', 'Socks']},
  yAxis: {},
  series: [{name: 'sales', type: 'bar', data: [5, 20, 36, 10, 10, 20]}],
};
chart.setOption(option);
```

## Quick templates

**Line** (category x, value y):

```javascript
const option = {
  xAxis: {type: 'category', data: ['A', 'B', 'C']},
  yAxis: {type: 'value'},
  series: [{type: 'line', data: [120, 200, 150]}],
};
```

**Pie** (no axes; `value` + `name` per slice):

```javascript
const option = {
  series: [{
    type: 'pie',
    data: [
      {value: 335, name: 'Direct Visit'},
      {value: 234, name: 'Union Ad'},
      {value: 1548, name: 'Search Engine'},
    ],
  }],
};
```

**Dataset + multiple series** (shared table; explicit `encode` avoids ambiguous column mapping):

```javascript
const option = {
  legend: {},
  tooltip: {},
  dataset: {
    source: [
      ['product', '2015', '2016', '2017'],
      ['Matcha Latte', 43.3, 85.8, 93.7],
      ['Milk Tea', 83.1, 73.4, 55.1],
    ],
  },
  xAxis: {type: 'category'},
  yAxis: {},
  series: [
    {type: 'bar', encode: {x: 'product', y: '2015'}},
    {type: 'bar', encode: {x: 'product', y: '2016'}},
    {type: 'bar', encode: {x: 'product', y: '2017'}},
  ],
};
```

## Events and actions

- **Listen**: `chart.on('click', (params) => { /* params.name, params.dataIndex, … */ })`.
- **Mouse events**: `click`, `dblclick`, `mousedown`, `mousemove`, `mouseup`, `mouseover`,
  `mouseout`, `globalout`, `contextmenu`.
- **Component events**: e.g. `legendselectchanged`, `datazoom` —
  see [API events](https://echarts.apache.org/api.html#events).
- **Programmatic**: `chart.dispatchAction({ type: 'highlight', seriesIndex: 0, dataIndex: 1 })` —
  see [action](https://echarts.apache.org/api.html#action).
- **Blank canvas clicks**: use
  `chart.getZr().on('click', (e) => { if (!e.target) { /* blank */ } })`.

## Dynamic data and resize

- **Update**: `chart.setOption(newPartialOption)` merges; use `setOption(opt, { notMerge: true })`
  to replace.
- **Resize**: `window.addEventListener('resize', () => chart.resize())` or call after layout
  changes.
- **Line gaps**: use `'-'` in `series.data` for missing points (line breaks, not zero).

## Tree-shakeable bundle (production)

Register only charts/components/renderers you need via `echarts/core` + `echarts.use([...])`. *
*Always** register `CanvasRenderer` or `SVGRenderer`. Example pattern
in [references/advanced-patterns.md](references/advanced-patterns.md).

## Documentation map

| Topic                                     | File                                                               |
|-------------------------------------------|--------------------------------------------------------------------|
| Bar, line, pie, scatter details           | [references/chart-types.md](references/chart-types.md)             |
| Tree-shaking, TS types, events, SSR notes | [references/advanced-patterns.md](references/advanced-patterns.md) |

## Constraints

- **MUST** give the chart container non-zero dimensions before or right after init.
- **MUST** call `resize()` when the container size changes.
- **SHOULD** use tree-shakeable imports for large apps to limit bundle size.
- **SHOULD** dispose instances when removing the DOM to avoid leaks.

## Official references

- [Handbook — Get Started](https://echarts.apache.org/handbook/en/get-started/)
- [Option reference](https://echarts.apache.org/option.html)
- [API](https://echarts.apache.org/api.html)
