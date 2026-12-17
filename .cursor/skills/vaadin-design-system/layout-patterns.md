# Layout patterns (Vaadin Flow)

Conventions for **business / admin** web apps (e.g. tenant and internal dashboards). Pair
with [components.md](components.md) and [SKILL.md](SKILL.md).

---

## 1. App shell (root layout)

**Goal:** Global nav + stable header + main content area for routed views.

**Components:** `AppLayout`, `SideNav` / `SideNavItem`, optional `DrawerToggle`, optional user menu
in navbar.

**Rules:**

- Declare **one** `AppLayout` as `@Layout` for the app (do not nest another).
- Put **app-wide** nav in **drawer**; put **view title** or **context actions** in **navbar** as
  needed.
- Register routes with `Route` on view classes; side nav items point to those routes.
- If using **reactive** or security-sensitive menus, build `SideNav` items after auth is known.

```java

@Layout
public class MainLayout extends AppLayout {

  public MainLayout(AuthenticatedUser user) {
    DrawerToggle toggle = new DrawerToggle();
    H1 title = new H1("Canggih");
    title.getStyle().set("font-size", "var(--lumo-font-size-l)").set("margin", "0");

    SideNav nav = new SideNav();
    nav.addItem(new SideNavItem("Conversations", ConversationsView.class));
    nav.addItem(new SideNavItem("Queue", QueueView.class));

    addToNavbar(toggle, title);
    addToDrawer(nav);
  }
}
```

**Scrolling:** Default **auto** height App Layout uses **window** scroll; **full-height**
`AppLayout` + `Grid` needs **100%** height chain (see “Data grid view”).

---

## 2. List + toolbar (data grid view)

**Goal:** Search/filter row, global actions, primary `Grid` filling remaining space.

**Structure:** `VerticalLayout` (view root, `setSizeFull()`, `setPadding(true)`)

- Row 1: `HorizontalLayout` — `TextField` (search) + `Button` (primary action) + `MenuBar` or
  secondary buttons
- Row 2: `Grid` or `TreeGrid` — `setSizeFull()`

**Tips:**

- Use `Grid` column APIs for sortable columns; for heavy data use **lazy** `DataProvider`.
- Keep **selection** and **selection-scoped** actions in one **toolbar**; avoid duplicating the same
  action in multiple places.
- If the grid must fill the viewport, set **parent chain** to full height: `AppLayout` content →
  `VerticalLayout` → `Grid` (and avoid double scrollbars: prefer **content area** scroll for grid,
  not both window and grid, depending on `AppLayout` height mode per docs).

---

## 3. Form view (create / edit)

**Goal:** Grouped fields, validation, clear primary/secondary actions.

**Structure:**

- `FormLayout` for fields (responsive steps for 1 vs 2 columns)
- `Binder<T>` for binding + validation
- `HorizontalLayout` for buttons: **Save** (primary) **first**, **Cancel** / **Back** (tertiary) per
  form placement rules
- For long forms, split into `Details` or `TabSheet`-style `Tabs` with careful validation summary

```java
Binder<Workspace> binder = new Binder<>(Workspace.class);
TextField name = new TextField("Name");
binder.

forField(name).

asRequired().

bind(Workspace::getName, Workspace::setName);

FormLayout form = new FormLayout(name /* ... */);
Button save = new Button("Save", e -> {
  if (binder.writeBeanIfValid(model)) { /* persist */ }
});
save.

addThemeVariants(ButtonVariant.LUMO_PRIMARY);

Button cancel = new Button("Cancel", e -> { /* navigate back */ });
HorizontalLayout actions = new HorizontalLayout(save, cancel);
```

**Errors:** Use `InvalidValueException` from binder, and/or `Span` for helper/error text. Do not
rely on `Notification` as the only inline error for fields.

---

## 4. Master–detail and split content

**Goal:** List on one side, detail on the other; responsive collapse.

**Options:**

- **`MasterDetailLayout`**: When you want the built-in **overlay** / responsive behavior (per docs
  and design).
- **`SplitLayout`**: Two panes with draggable splitter when both should stay visible on desktop.
- **Dialog detail:** Select row → open `Dialog` with form (good for few edits, less for heavy
  comparison).

**Grid selection** drives detail:
`grid.asSingleSelect().addValueChangeListener(e -> { /* update detail */ });`

---

## 5. Dashboard / cards

**Goal:** At-a-glance metrics and short lists.

**Components:** `Card`, `Grid` (small), `Chart`, or `Dashboard` (when product uses the dashboard
component and licensing allows).

**Layout:** `HorizontalLayout` with wrapping, or `Grid` in **CSS** sense via responsive columns
using `FormLayout`/`HorizontalLayout` + width constraints; for equal-height tiles, prefer consistent
`Card` content structure and `flex` / max-width in theme CSS.

---

## 6. Dialogs and drawers for secondary tasks

**Dialog:** Short forms, confirm flows, wizards. Set `header`/`footer` explicitly; cap width (
`setWidth` / `setMaxWidth`).

**Notification:** Toasts for success/failure of background or non-blocking ops — **not** a
substitute for form field errors.

**Drawer (AppLayout):** Application navigation, not a generic slide-over panel — for transient
panels consider `Dialog` or `Drawer` in overlay components per UX.

---

## 7. Example: “complaint queue” admin surface

| Concern     | Choice                                                                    |
|-------------|---------------------------------------------------------------------------|
| List        | `Grid<Complaint>` with sortable columns, row theme for urgency optional   |
| Status      | `Span` with `theme` `badge` + `error`/`warning`/`success` or `contrast`   |
| Summary     | `Details` in row, or `Grid` row + side panel in `MasterDetailLayout`      |
| Row actions | `ContextMenu` on row, or `MenuBar` in toolbar for selection-based actions |
| Row click   | `ItemClickListener` to open `Dialog` with full case                       |

This maps common patterns from the component docs (Button + Grid) to an operational **queue** view.

---

## 8. Performance and structure

- Prefer **one** `Grid` with **lazy** data for large sets.
- `VirtualList` for very long **non-grid** lists with template rendering.
- Avoid creating new `Component` trees on every **poll**; update models and refresh `Grid` via
  `getDataProvider().refreshItem`.

---

## 9. Styling the shell

- Use **Lumo** tokens in global CSS for brand: `--lumo-primary-color`, fonts, radii.
- For per-view spacing, `VerticalLayout` / `HorizontalLayout` **spacing and padding** APIs first;
  fall back to `LumoUtility` classes for quick adjustments.

---

## 10. Testing hooks

For UI tests (Test Bench / page objects), set **`id`/`className`/`data-testid`** (via
`element.setAttribute`) on stable toolbars and primary `Grid` — coordinate with the team’s testing
strategy.
