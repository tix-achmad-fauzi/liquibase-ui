# Vaadin components reference (Flow)

Use with [SKILL.md](SKILL.md). Import classes from `com.vaadin.flow.component.*` unless noted.
Prefer **documented theme names** on each component’s **Styling** page for the project’s Vaadin
version.

---

## Data entry

### Checkbox

**When:** Binary on/off; use `Checkbox` / `CheckboxGroup` for multiple options.

```java
Checkbox remember = new Checkbox("Remember me");
```

### Combo Box

**When:** Many options, type-ahead filtering, lazy data.

```java
ComboBox<Person> combo = new ComboBox<>("Assignee");
combo.

setItems(persons);
combo.

setItemLabelGenerator(Person::getName);
```

### Custom Field

**When:** Multiple controls must act as **one** field (single value / validation).

```java
CustomField<LocalTime> timeRange = new CustomField<>() {
  private final TimePicker start = new TimePicker();
  private final TimePicker end = new TimePicker();
  // init layout, set presentation value from model, etc.
};
```

### Date Picker / Date Time Picker

**When:** Date-only vs date+time; respect locale and user format settings.

```java
DatePicker due = new DatePicker("Due date");
DateTimePicker start = new DateTimePicker("Starts");
```

### Email Field

**When:** Email addresses; extends `TextField` with email-oriented defaults.

```java
EmailField email = new EmailField("Work email");
```

### List Box

**When:** Visible list of options (no overlay); single or multi selection APIs.

```java
ListBox<String> list = new ListBox<>();
list.

setItems("A","B","C");
```

### Message Input

**When:** Chat or comment composer (send action, often with `MessageList`).

```java
MessageInput input = new MessageInput();
input.

addSubmitListener(e ->{ /* send e.getValue() */ });
```

### Multi-Select Combo Box

**When:** Multiple selections with filterable overlay.

```java
MultiSelectComboBox<String> tags = new MultiSelectComboBox<>("Tags");
tags.

setItems("a","b");
```

### Number Field

**When:** Numeric input with step/min/max; avoid for formatted non-numeric strings.

```java
NumberField qty = new NumberField("Quantity");
qty.

setMin(0);
qty.

setStep(1);
```

### Password Field

**When:** Secrets; never log value; consider strength rules at service layer.

```java
PasswordField pwd = new PasswordField("Password");
```

### Radio Button Group

**When:** Exactly one choice from a small fixed set (mutually exclusive).

```java
RadioButtonGroup<String> plan = new RadioButtonGroup<>("Plan");
plan.

setItems("Basic","Pro","Enterprise");
```

### Rich Text Editor

**When:** Formatted text that must round-trip as HTML; sanitize on server if persisted.

```java
RichTextEditor rte = new RichTextEditor();
rte.

setValue("<p>…</p>");
```

### Select

**When:** Overlay list without built-in filtering (smaller lists).

```java
Select<String> country = new Select<>("Country");
country.

setItems("ID","SG");
```

### Slider

**When:** Continuous or stepped numeric value in a range.

```java
Slider volume = new Slider(0, 100);
volume.

setValue(50.0);
```

### Text Field

**When:** Single-line arbitrary text; set `maxLength`, `clearButtonVisible` as needed.

```java
TextField name = new TextField("Name");
name.

setRequiredIndicatorVisible(true);
```

### Text Area

**When:** Multi-line text, descriptions, notes.

```java
TextArea notes = new TextArea("Notes");
notes.

setMaxLength(2000);
```

### Time Picker

**When:** Time without date.

```java
TimePicker start = new TimePicker("Start time");
```

### Upload

**When:** File selection and progress; wire `Receiver`, `SucceededListener`, size/MIME limits on
server.

```java
MemoryBuffer buffer = new MemoryBuffer();
Upload upload = new Upload(buffer);
upload.

addSucceededListener(e ->{
InputStream in = buffer.getInputStream(); });
```

**A11y:** Associate labels; show validation with `Span` + `Helper` pattern or form messages.

---

## Visualization and interaction

### Accordion

**When:** Collapsible sections; one or many panels open.

```java
Accordion acc = new Accordion();
acc.

add("Details",detailsLayout);
```

### Auto Grid / Auto Form / Auto CRUD

**When:** Rapid UI bound to backend metadata (conventions apply); use for admin-style UIs when
appropriate.

### Avatar

**When:** User/org identity; image or initials fallback.

```java
Avatar av = new Avatar("Jane Doe");
av.

setImage("https://…/pic.png");
```

### Badge

**When:** Status, counts, short tags. Use theme `badge` + semantic color.

```java
Span status = new Span("Active");
status.

getElement().

getThemeList().

add("badge success");
```

### Button

**When:** Actions; see [SKILL.md](SKILL.md) for variants and placement.

```java
Button primary = new Button("Save", e -> {
});
primary.

addThemeVariants(ButtonVariant.LUMO_PRIMARY);
```

### Charts

**When:** Time series, categories, financial charts; separate documentation for series and styling.

### Card

**When:** Grouping related content + actions; dashboard tiles.

```java
Card card = new Card();
card.

setHeader(new H3("Title"));
    card.

add(new Paragraph("Body"));
```

### Confirm Dialog

**When:** Confirm delete, irreversible actions; prefer explicit labels on buttons.

```java
ConfirmDialog dialog = new ConfirmDialog("Delete?", "This cannot be undone.", "Delete", e -> {
}, "Cancel", e -> {
});
```

### Context Menu

**When:** Right-click or overflow menu on arbitrary component.

```java
ContextMenu menu = new ContextMenu(target);
menu.

addItem("Edit",e ->{});
```

### CRUD

**When:** Full list + editor for an entity with standard patterns (grid + form).

### Details

**When:** Expandable summary + body (lighter than `Accordion` for single block).

```java
Details d = new Details("Summary", new Span("Hidden content"));
```

### Dialog

**When:** Modal tasks, wizards, nested forms; limit width for readability.

```java
Dialog dlg = new Dialog();
dlg.

setHeaderTitle("Edit");
dlg.

add(new FormLayout(/* fields */));
    dlg.

getFooter().

add(new Button("Close", e ->dlg.

close()));
```

### Grid

**When:** Tabular data, sorting, lazy items, column renderers.

```java
Grid<Person> grid = new Grid<>(Person.class, false);
grid.

addColumn(Person::getName).

setHeader("Name").

setSortable(true);
grid.

setItems(dataSource);
```

### Grid Pro

**When:** Inline edit with full keyboard navigation on top of `Grid`.

### HTML elements (`Html`, native elements)

**When:** Marketing copy or when no Vaadin component fits; mind XSS if content is dynamic.

### Icons (`Icon` + `VaadinIcon`)

**When:** Supplement labels; icon-only needs `aria-label` / `Tooltip`.

```java
Button close = new Button(new Icon(VaadinIcon.CLOSE_SMALL));
close.

setAriaLabel("Close");
```

### Markdown

**When:** Render Markdown to HTML; sanitize if user-supplied.

### Map

**When:** Geographic maps; provider and API per docs.

### Menu Bar

**When:** Horizontal actions with optional submenus (desktop toolbars).

```java
MenuBar bar = new MenuBar();
bar.

addItem("File",e ->{});
```

### Message List

**When:** Chat history, activity feed.

```java
MessageList list = new MessageList();
list.

setItems(/* List<MessageListItem> */);
```

### Notification

**When:** Non-blocking feedback; position and duration matter.

```java
Notification.show("Saved",3000,Notification.Position.BOTTOM_START);
```

### Popover

**When:** Contextual panel anchored to an element (not full modal).

### Progress Bar

**When:** Determinate/indeterminate long operations.

```java
ProgressBar bar = new ProgressBar();
bar.

setIndeterminate(true);
```

### Scroller

**When:** Constrain height/width and scroll inner content.

```java
Scroller sc = new Scroller(content);
sc.

setSizeFull();
```

### Side Navigation (`SideNav`)

**When:** Vertical app nav in `AppLayout` drawer.

```java
SideNav nav = new SideNav();
nav.

addItem(new SideNavItem("Inbox", InboxView .class));
```

### Spreadsheet

**When:** Excel-like sheet; separate licensing/usage patterns.

### Tabs

**When:** Switch related content in one place without route change (or combine with routes if
needed).

```java
Tabs tabs = new Tabs(new Tab("One"), new Tab("Two"));
```

### Tooltip

**When:** Extra info on hover/focus; pair with short control labels.

```java
Button help = new Button("Info");
Tooltip.

forComponent(help).

withText("More context");
```

### Tree Grid

**When:** Hierarchical rows.

```java
TreeGrid<Node> tree = new TreeGrid<>();
tree.

addHierarchyColumn(Node::getName).

setHeader("Name");
```

### Virtual List

**When:** Very long homogeneous lists with template renderers.

**A11y:** Dialogs trap focus; notifications should not be the only error channel for forms.

---

## Layouts

### App Layout

**When:** Application root: navbar + drawer + content. **One per app shell.**
See [layout-patterns.md](layout-patterns.md).

### Dashboard

**When:** Tile-based dashboards; static or configurable widgets per product needs.

### Form Layout

**When:** Responsive label/field pairs; multi-column at wide widths.

```java
FormLayout form = new FormLayout();
form.

add(nameField, emailField);
form.

setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.

ResponsiveStep("30em",2));
```

### Horizontal Layout

**When:** Row alignment, toolbars, button groups.

```java
HorizontalLayout row = new HorizontalLayout(save, cancel);
row.

setJustifyContentMode(FlexComponent.JustifyContentMode.END);
```

### Login

**When:** Built-in login form layout; integrate with security config.

### Master–Detail Layout

**When:** Split master list and detail with responsive overlay behavior.

### Split Layout

**When:** Two-pane resizable split.

```java
SplitLayout split = new SplitLayout(listPanel, detailPanel);
```

### Vertical Layout

**When:** Default column stacking for view bodies.

```java
VerticalLayout root = new VerticalLayout();
root.

setPadding(true);
root.

setSpacing(true);
```

**A11y:** Landmarks: set page title; use headings inside views; side nav items should reflect
current route.

---

## Commercial / add-on note

Some components (e.g. **Grid Pro**, **Spreadsheet**, **Charts**) may require **subscription** or *
*add-on** modules. Confirm `pom.xml` / license before relying on them in generated code.
