# Figma — Vaadin Design System (handoff to Flow)

## Official files

- **Vaadin home / design system:** [Vaadin Design System](https://vaadin.com/design-system) — links
  to the **Figma library**, [component docs](https://vaadin.com/docs/latest/components), and
  theming.
- **Community Figma (reference in this project):** file key **`PWi3YnVSRgnvknyK834oco`**, “Vaadin
  Design System (Community)”. Example node from product links: `588:1056` (for deep-linking in
  Figma).

If MCP or API access to a file is **denied**, treat the published **Vaadin** kit
and [component pages](https://vaadin.com/docs/latest/components) as the source of truth; Figma is a
**companion** for layout and visual hierarchy.

---

## What the Figma kit represents

- **Lumo**-styled, vector instances of the same **Web Components** Vaadin documents.
- **States:** default, hover, focus, disabled, error — align with the component “Styling” and
  accessibility guidance in docs.
- **Layout frames** show **app patterns** (shell, list+detail) similar
  to [layout-patterns.md](layout-patterns.md), not 1:1 a single Java class.

---

## Map Figma → Flow (high level)

| Figma / frame concept                        | Flow implementation                                                                                          |
|----------------------------------------------|--------------------------------------------------------------------------------------------------------------|
| App frame with left rail + top bar + content | `AppLayout` + `SideNav` in drawer + `addToNavbar(...)` for title/avatar/actions                              |
| Page title area                              | `H1`–`H3` in navbar slot or in view `VerticalLayout` first child                                             |
| Primary navigation list                      | `SideNav` + `SideNavItem` (icons optional via `setPrefixComponent`)                                          |
| “Card” tile                                  | `Card` or `Div` with Lumo `contrast-5` background + border radius from theme                                 |
| Data table                                   | `Grid<T>`; column headers = `Grid` columns, not separate labels                                              |
| Toolbar above table                          | `HorizontalLayout` with `Button` / `TextField` / `MenuBar`                                                   |
| Form column                                  | `FormLayout` with fields                                                                                     |
| Button row in modal                          | `Dialog` `footer` with `Button`s (order per [Button docs](https://vaadin.com/docs/latest/components/button)) |
| Status pill                                  | `Span` + `getElement().getThemeList().add("badge")` + semantic theme                                         |
| Tooltip                                      | Figma “tooltip” spec → `Tooltip.forComponent(component).withText(...)`                                       |

---

## Map Figma component name → Java class (common)

Use **exact** names from the Figma **component set**; Vaadin and Figma use the same product names in
most cases.

| Figma / design label         | Java class (Flow)                                                |
|------------------------------|------------------------------------------------------------------|
| Button                       | `Button`                                                         |
| Text field                   | `TextField`                                                      |
| Text area                    | `TextArea`                                                       |
| Email field                  | `EmailField`                                                     |
| Number field                 | `NumberField`                                                    |
| Password field               | `PasswordField`                                                  |
| Date picker                  | `DatePicker`                                                     |
| Date time picker             | `DateTimePicker`                                                 |
| Time picker                  | `TimePicker`                                                     |
| Select                       | `Select`                                                         |
| Combo box                    | `ComboBox`                                                       |
| Multi-select combo box       | `MultiSelectComboBox`                                            |
| Checkbox                     | `Checkbox` / `CheckboxGroup`                                     |
| Radio button group           | `RadioButtonGroup`                                               |
| List box                     | `ListBox`                                                        |
| Upload                       | `Upload`                                                         |
| Grid                         | `Grid`                                                           |
| Tree grid                    | `TreeGrid`                                                       |
| Tabs                         | `Tabs` + `Tab`                                                   |
| Dialog                       | `Dialog`                                                         |
| Confirm dialog               | `ConfirmDialog`                                                  |
| Notification (toast)         | `Notification`                                                   |
| App layout                   | `AppLayout`                                                      |
| Form layout                  | `FormLayout`                                                     |
| Horizontal / vertical layout | `HorizontalLayout`, `VerticalLayout`                             |
| Split layout                 | `SplitLayout`                                                    |
| Scroller                     | `Scroller`                                                       |
| Menu bar                     | `MenuBar`                                                        |
| Context menu                 | `ContextMenu`                                                    |
| Side navigation              | `SideNav`                                                        |
| Avatar                       | `Avatar`                                                         |
| Badge (theme on span)        | `Span` + `badge` theme + variant                                 |
| Icons                        | `Icon` + `VaadinIcon`                                            |
| Progress bar                 | `ProgressBar`                                                    |
| Tooltip                      | `Tooltip`                                                        |
| Details                      | `Details`                                                        |
| Accordion                    | `Accordion`                                                      |
| Card                         | `Card`                                                           |
| Message list / message input | `MessageList`, `MessageInput`                                    |
| Rich text editor             | `RichTextEditor`                                                 |
| Charts                       | `Chart` (package per Vaadin charts setup)                        |
| Map                          | `Map` (when add-on is present)                                   |
| Master–detail layout         | `MasterDetailLayout`                                             |
| Dashboard                    | `Dashboard`                                                      |
| Auto Grid / Form / CRUD      | `AutoGrid`, `AutoForm`, `Crud` (as per product and dependencies) |

If Figma shows **Grid Pro** or **Spreadsheet**, confirm the project has the commercial modules
before generating code.

---

## Lumo tokens ↔ Figma color styles

Figma **styles** in the official kit are organized by **role** (primary, error, success, contrast
steps). In code, map **by role** to **Lumo variables** (see [lumo-tokens.md](lumo-tokens.md)):

| Design role (typical)       | Lumo entry point                                                                |
|-----------------------------|---------------------------------------------------------------------------------|
| Brand / links / primary CTA | `--lumo-primary-color*`, `Button` `LUMO_PRIMARY`                                |
| Page background             | `--lumo-base-color`                                                             |
| Surface / card subtle       | `--lumo-contrast-5pct` / `-10pct`                                               |
| Text primary                | `--lumo-body-text-color`, headings via typography                               |
| Muted / secondary           | `--lumo-secondary-text-color`, `--lumo-tertiary-text-color` (non-critical only) |
| Error                       | `--lumo-error-color*`, `ButtonVariant.LUMO_ERROR` where appropriate             |
| Success                     | `--lumo-success-color*`, `badge success` where appropriate                      |
| Warning                     | `--lumo-warning-color*`                                                         |
| Border / radius             | `--lumo-contrast-20pct` (hairline), `--lumo-border-radius-m` (controls)         |

**Do not** copy arbitrary hex from a one-off Figma **detached** layer if it conflicts with the role;
align to **token** and document exceptions in the theme.

---

## Spacing and grid

- Figma **8px** (or **4px**) grids map cleanly to **Lumo space** scale (`--lumo-space-xs`…`xl`) and
  `VerticalLayout`/`HorizontalLayout` **spacing** API.
- **Touch targets:** keep interactive controls at least near **`--lumo-size-m`** unless using *
  *compact** preset intentionally (business apps: prefer default sizing on primary flows).

---

## Typography

- Figma **type styles** (heading / body / small) should map to **Lumo font size** tokens (
  `--lumo-font-size-*` and `line-height`), not ad hoc font sizes, unless a marketing-only screen
  justifies a custom CSS class.

---

## Theme: Lumo vs Aura

- **Figma (community) kit** is aligned with **Lumo** in most public examples.
- **Aura** uses different visual language (e.g. transparency, gradients) — if the user’s app uses *
  *Aura**, read the **Aura** token pages in the docs and do **not** apply Lumo-only utility sheets
  blindly.

---

## When design and code differ

- **Z-index / overlays:** `Dialog` and `MenuBar` / `ContextMenu` manage overlays; Figma is static —
  trust the component.
- **Responsive drawer:** Figma may show **desktop and mobile** artboards; for behavior use *
  *AppLayout**’s [documentation](https://vaadin.com/docs/latest/components/app-layout) for
  navbar/drawer placement.
- **Data density:** for many rows, prefer `Grid` + **column reorder** / **hiding** patterns from
  docs instead of Figma’s static column width.

---

## Checklist for implementation from Figma

- [ ] Identify **shell** vs **routed view**; implement **one** `AppLayout`.
- [ ] Map each interactive control to a **Flow component** in the table above.
- [ ] Map colors to **Lumo roles**; update global CSS for brand, not one-off in each view.
- [ ] Reconcile **form** vs **dialog** vs **drawer** with product flow (single-page vs multi-step).
- [ ] Add **A11y:** labels, `aria-label` for icon buttons, `Tooltip` as needed.
- [ ] Verify **licensed** components (Pro, Charts) against `pom.xml`.

---

## See also

- [SKILL.md](SKILL.md) — when to use this skill
- [components.md](components.md) — API snippets
- [lumo-tokens.md](lumo-tokens.md) — full token list
- [layout-patterns.md](layout-patterns.md) — app structure patterns
