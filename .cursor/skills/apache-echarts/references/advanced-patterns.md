# Apache ECharts — advanced patterns

## Tree-shakeable imports

Full import pulls all charts and components:

```javascript
import * as echarts from 'echarts';
```

**Recommended for bundle size**: `echarts/core` + explicit `echarts.use([...])`. You **must**
register a renderer: `CanvasRenderer` or `SVGRenderer`.

```javascript
import * as echarts from 'echarts/core';
import { BarChart, LineChart } from 'echarts/charts';
import {
  TitleComponent,
  TooltipComponent,
  GridComponent,
  DatasetComponent,
  TransformComponent,
} from 'echarts/components';
import { LabelLayout, UniversalTransition } from 'echarts/features';
import { CanvasRenderer } from 'echarts/renderers';

echarts.use([
  BarChart,
  LineChart,
  TitleComponent,
  TooltipComponent,
  GridComponent,
  DatasetComponent,
  TransformComponent,
  LabelLayout,
  UniversalTransition,
  CanvasRenderer,
]);

const chart = echarts.init(document.getElementById('main'));
```

- Add chart modules from `echarts/charts` only for types you use (e.g. `PieChart`, `ScatterChart`).
- Add components from `echarts/components` (Legend, DataZoom, VisualMap, etc.) as needed.
- The ECharts example editor **“Full Code”** tab can generate a matching import list for a given
  option.

See [Import ECharts](https://echarts.apache.org/handbook/en/basics/import/).

## TypeScript: strict option typing

Compose option types from only the pieces you register:

```typescript
import * as echarts from 'echarts/core';
import { BarChart, LineChart } from 'echarts/charts';
import {
  TitleComponent,
  TooltipComponent,
  GridComponent,
  DatasetComponent,
} from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { BarSeriesOption, LineSeriesOption } from 'echarts/charts';
import type {
  TitleComponentOption,
  TooltipComponentOption,
  GridComponentOption,
  DatasetComponentOption,
} from 'echarts/components';
import type { ComposeOption } from 'echarts/core';

type ECOption = ComposeOption<
  | BarSeriesOption
  | LineSeriesOption
  | TitleComponentOption
  | TooltipComponentOption
  | GridComponentOption
  | DatasetComponentOption
>;

echarts.use([
  TitleComponent,
  TooltipComponent,
  GridComponent,
  DatasetComponent,
  BarChart,
  LineChart,
  CanvasRenderer,
]);

const option: ECOption = {
  // ...
};
```

This surfaces missing components at compile time.

## Events

**General handler** — `params` includes `componentType`, `seriesType`, `seriesIndex`, `name`,
`dataIndex`, `data`, `value`, `color`, etc.

```javascript
chart.on('click', (params) => {
  console.log(params.name, params.value);
});
```

**Filtered handler** — second argument is query string or object:

```javascript
chart.on('click', 'series.line', handler);
chart.on('mouseover', { seriesName: 'uuu' }, handler);
chart.on('click', { seriesIndex: 1, name: 'xx' }, handler);
```

**Component events** — e.g. legend toggles:

```javascript
chart.on('legendselectchanged', (params) => {
  const selected = params.selected[params.name];
  console.log(params.name, selected, params.selected);
});
```

Reference: [Event and Action](https://echarts.apache.org/handbook/en/concepts/event/), [API — events](https://echarts.apache.org/api.html#events).

## dispatchAction

Drive highlights, tooltips, legend selection from code:

```javascript
chart.dispatchAction({
  type: 'highlight',
  seriesIndex: 0,
  dataIndex: 2,
});
chart.dispatchAction({ type: 'downplay', seriesIndex: 0, dataIndex: 2 });
chart.dispatchAction({ type: 'showTip', seriesIndex: 0, dataIndex: 2 });
```

[List of actions](https://echarts.apache.org/api.html#action).

## Dynamic updates and merge behavior

- **Merge (default)** — `chart.setOption(partial)` updates nested fields without wiping unrelated
  parts.
- **Replace** — `chart.setOption(option, { notMerge: true })` for full reset.
- **Lazy update** — `lazyUpdate: true` batches redraws when applying many small changes.

## Resize and lifecycle

```javascript
const ro = new ResizeObserver(() => chart.resize());
ro.observe(containerElement);

// When removing the view:
ro.disconnect();
chart.dispose();
```

## Themes

```javascript
const chart = echarts.init(dom, 'dark');
// or register custom theme JSON then init by name
```

## Server-side rendering (SSR)

ECharts supports SSR for static images or hydration workflows. See
handbook [Server Side Rendering](https://echarts.apache.org/handbook/en/how-to/cross-platform/server/)
when generating charts on Node or in build pipelines.

## Security

Follow
ECharts [security guidelines](https://echarts.apache.org/handbook/en/best-practices/security/) when
embedding untrusted strings in `formatter`, labels, or titles (treat as UI text; avoid raw HTML
unless sanitized).
