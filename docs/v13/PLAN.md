# PLAN — liquibase-ui v13 / Close the UI gaps to the Claude design prototype

| Field            | Value                                                                                       |
|------------------|---------------------------------------------------------------------------------------------|
| **Version**      | docs/v13: visual and layout alignment of every screen with the current prototype            |
| **Builds on**    | [docs/v8](../v8/) (first design alignment), [docs/v12](../v12/), [docs/v7](../v7/) (Vaadin) |
| **Design input** | Claude design artifact "liquibase-ui", `project/liquibase-ui Prototype.dc.html`             |
| **Status**       | **Complete (2026-12-19).** Tasks 1–17 done; G35 accepted as a known difference              |
| **PRD / TECH**   | None (D1). Like v10–v12, this PLAN is the spec; AC1–AC14 below are the acceptance criteria  |

## Context

The design artifact (`https://claude.ai/artifact/7i3RZWrz5bmEhyfTFpNKcH`, slug
`3651d1ee-19c9-4b24-adb0-c82e340c3bfe`, version `1797496961-c66a`, last edited 2026-12-17) is
one interactive prototype covering the whole app: Sign in, First-time setup, the shell and all 15
`MainLayout` destinations, the Overview cell sheet, every dialog and the toast.

v8 aligned the app with an earlier version of this prototype that had artboards for 10 screens only.
Since then the prototype has:

- **added screens v8 styled "by analogy":** Changeset authoring, Schema tools, Preview & Execute,
  Drift detection, Settings, Sign in and First-time setup;
- **added the v12 features:** changeset delete button, the Promote "Tag (optional)" field, the
  Rollback tag picker;
- **dropped what v8 left open:** the prototype no longer shows nav count pills or a "Gate override
  on record" banner, and now shows the header extras (menu toggle, Schema tools, user menu) and
  every
  nav entry. v8 Open questions 2 and 3 and its "extra header items" difference are closed.

The texts in `messages_en.properties` already match the prototype almost word for word. The gaps
are in **layout, hierarchy and component styling**, listed below.

**How the gaps were found:** the prototype's markup and view-model script were read in full and
compared with the Java views and `liquibase-ui.css`. The running app was **not** screenshotted for
this draft. Task 12 does the side-by-side screenshot review (D4); gaps found only there are added to
this file.

## Skills (load before building each task)

- Every task: `vaadin-aura-design-system`, `theming`, `vaadin-layouts`, `reusable-components`,
  `ui-unit-testing`, `i18n-localization`.
- Grids and lists (Tasks 1, 5, 7, 8): `data-providers`.
- Forms (Tasks 6, 10, 11): `forms-and-validation`.
- Before editing `liquibase-ui-app`: `.claude/skills/vaadin-devloop/SKILL.md`
  (`liquibase-ui-app/AGENTS.md`).
- Check every styling hook (`::part()`, `--vaadin-*` properties) with the `vaadin` MCP
  (`get_component_styling`, `get_theme_css_properties`, version 25.3) before using it.
- Review: `code-quality/SKILL.md`.

## Decisions (2026-12-17)

| #  | Question                                   | Decision                                                                                                                                                                                            |
|----|--------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| D1 | Write a PRD/TECH for v13?                  | No. Visual alignment only; this PLAN plus the prototype is the spec.                                                                                                                                |
| D2 | Theme                                      | **Aura stays** (ADR-028/029). The prototype draws with Lumo tokens (`--lumo-*`); each is mapped to an existing `--lbui-*` alias built from Aura properties, as in v8. No Lumo import.               |
| D3 | Preview SQL: read-only `TextArea` or code? | **Code block, as in the prototype** (user, 2026-12-17). Replaces the v8 decision to keep the `TextArea`. Tests that read the `TextArea` move to the code block; the element id `preview-sql` stays. |
| D4 | How is the result verified?                | **Browserless UI tests per task, plus a final Playwright screenshot review** on seeded data against the prototype (user, 2026-12-17), as v8 Task 20 did.                                            |
| D5 | Plain HTML tables like the prototype?      | **No.** Keep Vaadin `Grid` (keyboard, lazy data, a11y). Match the look with CSS; single-column row lists hide the header row (G3).                                                                  |
| D6 | Content width                              | **Follow the prototype:** 1080px cap on form and operation screens, 1180px on Connections and Audit, a centered 680px column on First launch, full width on Overview, Changelogs and Drivers (G1).  |
| D7 | App-only states and behavior               | Kept, as in v8: loading, vault locked, no project, ADMIN-only actions, unavailable environments, the authoring "invalid changelog" result. They get the shared patterns, not new designs.           |
| D8 | Scope                                      | Visual and layout changes only. No new routes, services, ports, data or engine/store/core changes. New i18n keys only where a prototype label has no key yet (Overview cell sheet, G9).             |

---

## Gap inventory

`Prototype` is what the design shows; `Now` is the current code. Each gap names the task that fixes
it.

### Cross-cutting

| #  | Where                                                      | Prototype                                                                                                                                                                                                                                                                                                                                                      | Now                                                                                                                                                                                              | Task       |
|----|------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|------------|
| G1 | Page width                                                 | `max-width` 1080px: Authoring, Schema tools, Promote, Data fixes, Rollback, Preview, Locks, Drift, Settings. 1180px: Connections, Audit. 680px centered: First launch. Full width: Overview, Changelogs, Drivers.                                                                                                                                              | Every `lbui-page` is full width.                                                                                                                                                                 | 1          |
| G2 | Target / mode captions                                     | Promote "Promote into", Data fixes "Target connection": sentence-case secondary text inline before the toggle. Rollback and Preview: a field label (small, medium weight, secondary) **above** each toggle, bottom-aligned row.                                                                                                                                | Uppercase `lbui-eyebrow` inline before every toggle.                                                                                                                                             | 1, 7–9     |
| G3 | Single-column row lists                                    | No header row: rows start directly under the panel header (Changelogs, Gate evaluation, Data fixes, Rollback scope).                                                                                                                                                                                                                                           | Grid header row "Changeset" is shown.                                                                                                                                                            | 1, 5, 7, 8 |
| G4 | Copy buttons on code                                       | Small secondary (bordered) "Copy" / "Copy SQL" button **beside** the code, to its right (Rollback row SQL, Drivers missing coordinates).                                                                                                                                                                                                                       | `CodeBlock.withCopyButton` puts a tertiary icon button absolutely in the top-right corner.                                                                                                       | 1          |
| G5 | Vault status color                                         | Locked = warning (orange) dot and pill; unlocked = success.                                                                                                                                                                                                                                                                                                    | Locked dot is red (`--aura-red`).                                                                                                                                                                | 1          |
| G6 | SQL preview block (Promote, Data fixes, Rollback, Preview) | Heading row "SQL preview" with an inline tinted "Protected environment" pill. Before a preview: a dashed placeholder box "SQL that Liquibase will run (secrets redacted)". After: mono meta line "Fingerprint … · expires …", the label, the SQL in a grey mono `<pre>` (max 420px tall, scrolls), then small secondary "Copy SQL" and "Download SQL" buttons. | Separate solid red `ProtectedBadge` with a lock icon above the section; `H3` inside; read-only `TextArea` (empty but visible before a preview); Copy button with icon; Download is a plain link. | 2          |
| G7 | Execution result                                           | Success: green tinted banner with a check mark and "Executed. Audit id: …".                                                                                                                                                                                                                                                                                    | Plain `Paragraph` (`preview-result`, `data-outcome`) with no styling.                                                                                                                            | 2          |
| G8 | Preview button                                             | Text only.                                                                                                                                                                                                                                                                                                                                                     | Eye icon plus text.                                                                                                                                                                              | 2          |
| G9 | Toasts                                                     | Bottom center, dark, a leading icon (✓ success, ⚠ warning/error, ⧉ copied), shown 5 s.                                                                                                                                                                                                                                                                       | Bottom center, dark, no icon, shown 3 s.                                                                                                                                                         | 3          |

### Per screen

| #   | Screen              | Prototype                                                                                                                                                                                                                                                                                                                                                                         | Now                                                                                                                                                                      | Task  |
|-----|---------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------|
| G10 | Overview cards      | Header: name, then the "rank N" pill right after it; "Protected" pill alone at the right edge.                                                                                                                                                                                                                                                                                    | Rank and Protected pills together in the card's header suffix (right).                                                                                                   | 4     |
| G11 | Overview cell sheet | Top: uppercase eyebrow "Environment: dev" above the mono changeset id; a bordered 28px ✕ close button at the right. Below: the state chip on its own line, the origin "file · author", an optional note, then a bordered table headed "DATABASECHANGELOG row" with four label/value rows: Executed, Deployment, Checksum in the database, Checksum in the changelog.             | Card title is the id; chip and a tertiary close icon in the header; eyebrow after the header; executed + deployment as one prose line; both checksums as one prose line. | 4     |
| G12 | Changelogs header   | The mono folder path with the "Promotion-gated" / "Free-running" pill right after it (left side); the tracking-table note below.                                                                                                                                                                                                                                                  | The mode pill sits in the header actions at the right.                                                                                                                   | 5     |
| G13 | Changelogs delete   | 28px square button with an error-tinted border and a trash icon, after the hint.                                                                                                                                                                                                                                                                                                  | Tertiary error icon button (no border).                                                                                                                                  | 5     |
| G14 | Authoring           | One panel whose title switches "Step 1 of 2: Metadata" / "Step 2 of 2: SQL"; 20px body padding; step 1 fields in an auto-fit two-column grid (min 380px); Changeset id read-only with a dashed border; id and file name mono; step 2 starts with the "Writes … Nothing runs against a database." sentence. With no logical database the page shows only the empty-state sentence. | Two panels shown in turn; default `FormLayout` spacing on an unpadded card; plain read-only id; non-mono id/file; the no-database message sits inside the form.          | 6     |
| G15 | Schema tools        | Each panel body padded 20px; intro paragraph capped at 80ch; field row wraps with fixed widths (Reference 220, Target 220, Schema 240; Source 220, Output 320, mono) and the Compare / Plan button aligned with the inputs' bottom edge.                                                                                                                                          | Unpadded body; `HorizontalLayout` of default-width fields; button aligned to the top of the row.                                                                         | 6     |
| G16 | Promote prefix card | No header strip: one tinted (subtle surface) bordered card, 20px padding. Left: eyebrow "Promotable prefix", the count in a very large bold face, the explanation (64ch). Right: a 224px column with Preview, Promote, Override gate…, Remove override stacked.                                                                                                                   | A `Panel` with a header strip titled "Promotable prefix"; the count is `xl` semibold.                                                                                    | 7     |
| G17 | Promote gate rows   | A 26px row-number column on the left; the mono id with the reason under it; the chip and actions right-aligned (max 340px). "View diff" is a small secondary (bordered) button.                                                                                                                                                                                                   | Number and id on one line, reason below spanning the row; "View diff" is tertiary.                                                                                       | 7     |
| G18 | Promote diff dialog | 680px wide; "Recorded where deployed" block tinted red, "Current file" block tinted green.                                                                                                                                                                                                                                                                                        | 40rem; two untinted code blocks.                                                                                                                                         | 7     |
| G19 | Promote tag field   | "Tag (optional)" at its natural width under the gate panel.                                                                                                                                                                                                                                                                                                                       | Full width.                                                                                                                                                              | 7     |
| G20 | Data fixes rows     | Checkbox top-aligned; id and "file · author · contexts" stacked to its right; chip at the right.                                                                                                                                                                                                                                                                                  | Checkbox and id on a baseline; meta line under the checkbox column.                                                                                                      | 8     |
| G21 | Rollback inputs     | Row of labelled controls, bottom-aligned: "Target connection" toggle, "Method" toggle, then the count stepper / tag combo (380px) / UTC date field, each with its label above.                                                                                                                                                                                                    | One inline row with eyebrows; labels only on the inputs.                                                                                                                 | 8     |
| G22 | Preview & Execute   | No panel around the selectors: a plain wrapping row with "Connection" and "Operation" toggles, label above each.                                                                                                                                                                                                                                                                  | Selectors inside a bordered `Panel` with eyebrow captions.                                                                                                               | 9     |
| G23 | Connections         | List column 260px. Form header: title (medium size) with the engine pill **next to it** on the left; Test connection + Save at the right.                                                                                                                                                                                                                                         | List column 280px; engine pill sits with the buttons at the right.                                                                                                       | 10    |
| G24 | Locks               | One row: the summary note at the left, a small secondary "Refresh" (no icon) at the right.                                                                                                                                                                                                                                                                                        | Summary, then a separate Refresh button with an icon on its own line.                                                                                                    | 10    |
| G25 | Drift detection     | Intro paragraph (88ch) and the input row placed directly on the page, no panel; "Check drift" is a **filled** primary button aligned to the inputs' bottom edge; fields 240 / 260 / 220px.                                                                                                                                                                                        | Intro and inputs inside a `Panel`; Check drift is primary-outline.                                                                                                       | 10    |
| G26 | First launch        | Neutral icon tile (subtle surface, line border, tertiary glyph); 26px step numbers; "Recent projects" title (medium, semibold) and the project links **centered**.                                                                                                                                                                                                                | Accent-tinted tile; 28px numbers; left-aligned `H3` list.                                                                                                                | 11    |
| G27 | Sign in / Setup     | Page on a subtle tinted background; card max 420px, 32px padding, 20px gaps; brand row = 36px mark + bold "liquibase-ui" + "Unofficial community UI" beside it; "Administrator account created…" as a green banner; "Sign-in failed" as a red banner.                                                                                                                             | Full logo image with the subtitle under it; card 28rem / 28px; the setup-complete text is a plain paragraph; the error is `LoginForm`'s own look.                        | 11    |
| G28 | Settings            | Content capped at 1080px (G1); vault pill orange when locked (G5).                                                                                                                                                                                                                                                                                                                | Full width; locked pill already warning, footer dot red.                                                                                                                 | 1, 11 |

### Gaps found by the Task 12 screenshot review (2026-12-17)

Found on the production JAR with seeded data (see "Results"). None has a task yet: Task 12 only
edits this file, so each needs a decision from the user (add a Task 13, or accept as a known
difference). Ordered by how visible they are.

| #   | Where               | Prototype / plan says                                                               | Now (observed)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         | Evidence                                                          |
|-----|---------------------|-------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------|
| G29 | Authoring, step 1   | G14: two-column auto-fit grid (min 380px), 20px body padding, nothing clipped.      | One column. The fields are wider than the card, so they overflow its right edge and the select chevrons are clipped (1440 and 1024px). `#authoring-step-metadata` is a `VerticalLayout` with `margin: 20px; width: auto` from `lbui-panel--roomy`, but it still measures 1030px in a 1032px card; the `FormLayout` (`setColumnWidth("380px")`, 2 columns) does not split.                                                                                                                                              | `22-authoring-light-1440`, `60-authoring-light-1024`              |
| G30 | Toasts              | G9: bottom center, dark, leading icon, 5 s, for every toast.                        | Only the 4 call sites that use `Toasts.show` do this. 14 sites build `new Notification(...)` or `Notification.show(...)` themselves (`BackgroundTasks`, `DriversView`, `LocksView`, `SettingsView`, `PromoteView`, `GenerateChangelogPanel`, `DataFixesView`, `FirstLaunchSteps`, `FirstLaunchView`, `connections/Notices`, `AuthoringResult`, `RollbackView`). They render **bottom-left**, with no icon. Measured: card at x=8, width 373, no icon, for "Copied to the clipboard." and for the failed-preview toast. | `46-toast-copied-light-1440`, `93-preview-failed-toast-dark-1440` |
| G31 | Changelogs delete   | G13: 28px square with an error-tinted border and a trash icon.                      | 28×28 and the trash icon are right, but the border is transparent (`1px solid rgba(0,0,0,0)`). `--vaadin-button-border-color` is set on `.lbui-delete-button`, but the tertiary variant's own border color wins, so only the red icon shows.                                                                                                                                                                                                                                                                           | `40-changelogs-delete-light-1440`                                 |
| G32 | Schema tools        | G15: field row bottom-aligned; Compare / Plan aligned with the inputs' bottom edge. | The helper text under Schema and Output file raises those fields' height, so their inputs sit about 45px higher than Reference / Target / Source, and the button lines up with the helper text, not the input. Drift detection puts its helper text above the input and does not have this.                                                                                                                                                                                                                            | `34-schema-tools-light-1440`                                      |
| G33 | Rollback inputs     | G21: a labelled group each, label above, small medium-weight secondary text.        | "Target connection" and "Method" use the `lbui-labelled` caption; the count stepper keeps the default field label (larger, darker, 13px lower), so the three groups do not share a label baseline.                                                                                                                                                                                                                                                                                                                     | `25-rollback-light-1440`                                          |
| G34 | SQL preview buttons | G6: small secondary "Copy SQL" and "Download SQL".                                  | Copy SQL has the accent border and text; Download SQL is neutral grey with black text.                                                                                                                                                                                                                                                                                                                                                                                                                                 | `10-preview-sql-light-1440`                                       |

| G35 | Locks, Promote, captions | G24: Refresh "at the right"; G16: prefix card in the gate panel's
column; G2: caption before the toggle. | (a) Locks: the small Refresh sits right after the summary
text, not at the row's right edge; (b) Promote: the prefix card is 844px wide, the gate panel below
1032px; (c) Promote and Data fixes captions leave a 45–55px gap before the toggle. |
`28-locks-light-1440`, `23-promote-light-1440` |

G29–G34 are defects against the plan. G35 **cannot be judged without the prototype** (the artifact
returns 403 to anonymous requests, so the design was not opened); the user decides it in Task 17
(AC14). Tasks 13–16 fix G29–G34; Task 17 covers G35.

### Already aligned (no work)

Shell (248px sidebar, 64px header, title · subtitle, logical-database selector, Schema tools, user
menu with role and sign out, vault footer), Overview matrix and legend, Data fixes count and action
row, Rollback scope rows with per-changeset SQL, Drivers header, sandbox and missing-driver banners
and table columns, Audit expandable rows with the three-column detail and SQL, Connections
environments and logical-database tables, every confirm dialog (danger confirm in red), Settings
Appearance and Users panels, First launch step cards and actions.

### Known differences kept

1. **Audit list height:** the prototype list grows with its rows; the app keeps the lazy `Grid` at
   70vh because the log can hold hundreds of events (Open question 2).
2. **Logical-database selector:** the prototype draws a native select; the app keeps its
   `ComboBox` (Open question 1).
3. **App-only states (D7):** no design exists for them; they reuse `Banner`, `Panel` and chips.
4. **G35 (accepted by the user, 2026-12-19):** Locks "Refresh" sits right after the summary text
   rather than at the row's right edge; the Promote prefix card (844px) is narrower than the gate
   panel below it (1032px); Promote and Data fixes captions leave a 45–55px gap before the toggle.
   Not compared pixel for pixel with the prototype (the artifact returns 403 to anonymous
   requests).

---

## Summary

Finish the design alignment v8 started, against the prototype as it is now. Three shared changes
carry most of the work:

1. **A shared layer in `liquibase-ui.css` and `app.ui`:** page-width modifiers, sentence-case and
   stacked field captions, headless single-column grids, a side-by-side copy button on
   `CodeBlock`, a success kind for `Banner`, and the orange locked-vault color.
2. **A rebuilt SQL preview block in `PreviewExecutePanel`:** heading with an inline protected
   pill, dashed placeholder, the SQL in a `CodeBlock` (D3), small Copy / Download buttons, and the
   result as a success or error `Banner`. Promote, Data fixes, Rollback and Preview all use it.
3. **Toasts with an icon, shown 5 s.**

Then each screen gets its own fixes (G10–G28). Behavior does not change. Every element id stays, so
the browserless tests remain the functional check; they change only where structure changes on
purpose (D3, G11, G14).

## Assumptions

- The prototype's sample data (orders-service, `2026110209-0001-create-orders`, …) is demo
  content, not text to copy.
- Lumo sizes map to Aura: `--lumo-font-size-xxs/xs/s/m/l/xxl` → `--aura-font-size-*` or the existing
  `lbui-*` classes; `--lumo-contrast-5pct` → `--lbui-surface-subtle`; `-10pct` →
  `--lbui-tint-neutral-strong-bg`; `-20pct` → `--lbui-line`;
  `--lumo-{success,error,warning,primary}-color-10pct`
  → the matching `--lbui-tint-*-bg`; `--lumo-*-text-color` →
  `--aura-{green,red,orange,accent}-text`.
- Views stay under the 250-line guardrail (`AppArchitectureGuardrailTest`). Near the limit today:
  `DriftView` 217, `PromoteView` 211, `RollbackView` 234, `ConnectionsView` 193. Extract a part
  class rather than grow them.
- No inline styles or literal colors in Java (v8 AC-V8-6 guardrail); every rule goes to
  `liquibase-ui.css`.

## Impact analysis

### Files to be created

- None required. A small part class may be extracted where a view would pass 250 lines (for
  example `view/drift/DriftInputs.java`), named in the task that needs it.

### Files to be modified

- `liquibase-ui-app/src/main/resources/META-INF/resources/styles/liquibase-ui.css` (every task)
- `liquibase-ui-app/src/main/resources/i18n/messages_en.properties` (Task 4 only)
- `app/ui/`: `CodeBlock`, `Banner`, `Toasts`, `PreviewSqlSection`, `PreviewExecutePanel`,
  `PreviewActionBar`, `ExecutionResultNote`, `ProtectedBadge`
- `app/layout/VaultStatusFooter` (CSS only, unless the dot needs a state attribute change)
- `app/view/overview/`: `EnvironmentCards`, `CellDetail`
- `app/view/changelogs/ChangelogCard`
- `app/view/authoring/`: `AuthoringView`, `MetadataStep`
- `app/view/schematools/`: `SchemaDiffPanel`, `GenerateChangelogPanel`
- `app/view/promote/`: `PromoteView`, `PrefixCard`, `GateList`, `DiffDialog`, `PromotionTagField`,
  `TargetBar`
- `app/view/datafixes/`: `DataFixesView`, `DataFixList`, `DataFixTargetBar`
- `app/view/rollback/`: `RollbackView`, `RollbackTargetInput`, `RollbackScopeList`
- `app/view/preview/PreviewView`
- `app/view/connections/`: `ConnectionsView`, `ConnectionForm` (or its selectors helper)
- `app/view/locks/LocksView`, `app/view/drift/DriftView`, `app/view/drivers/DriversView`
- `app/view/firstlaunch/`: `FirstLaunchView`, `RecentProjectsList`
- `app/view/login/LoginView`, `app/view/setup/SetupView`, `app/view/settings/SettingsView`
- Phase D (Tasks 13–16) also touches `app/ui/BackgroundTasks`, `app/view/connections/Notices`,
  `app/view/authoring/AuthoringResult`, `app/view/firstlaunch/FirstLaunchSteps` and the other
  views that build a `Notification` directly (full list in Task 14)
- The matching tests under `liquibase-ui-app/src/test/java/.../app/` (only where structure changes)

### Files that must NOT be touched

- `liquibase-ui-core`, `-engine`, `-store`, `-cli`, `-dist`
- `docs/v1`–`docs/v12` (cross-links only)
- Security configuration, routes, `NavigationRegistry` entries, services in `app/service`

### New dependencies

None. No npm package, no `@CssImport`, no web font.

## Implementation steps

### Phase A — Shared layer

- [x] Task 1: Shared CSS and `app.ui` building blocks (G1–G5)
    - What:
        - Page widths: add `lbui-page--narrow` (`max-width: 1080px`), `lbui-page--wide`
          (`1180px`) and keep First launch's 680px column. Apply the class to each view named in
          G1 (one line per view).
        - Captions: `lbui-caption` (sentence case, small, secondary, inline) and a
          `lbui-labelled` wrapper that stacks a field-style label (small, medium weight, secondary)
          over a control. Used by Tasks 7–9.
        - Headless lists: `lbui-table--headless` hides the header row of a single-column
          `Grid`. Confirm the hook with the `vaadin` MCP (`get_component_styling`, grid, 25.3)
          first; keep the header text set so the column stays labelled for assistive tech if the
          hook allows it.
        - `CodeBlock.withCopyButton`: lay the code and a small secondary "Copy" button side by
          side (flex row, button at the right, no icon) instead of the absolute top-right tertiary
          button. Drivers' missing coordinates and Rollback row SQL pick this up unchanged.
        - `Banner.Kind.SUCCESS` (check icon, `role="status"`, green tint).
        - Vault: locked dot and pill in the warning color.
    - Files: `liquibase-ui.css`, `ui/CodeBlock.java`, `ui/Banner.java`, the views named in G1,
      `ui/KeyValueCodeBlockTest.java`, `ui/PillBannerTest.java`
    - Verify: `./mvnw -pl liquibase-ui-app -am test`. New assertions: `Banner` SUCCESS has role
      `status` and class `lbui-banner--success`; `CodeBlock` copy button is a secondary button
      after the code element; each G1 view carries its width class. `StylesheetTokensTest` and the
      inline-style guardrail stay green.

- [x] Task 2: SQL preview block (G6–G8, D3)
    - What:
        - `PreviewSqlSection`: a heading row with `H3` "SQL preview" and, when the target is
          protected, a tinted error pill "Protected environment" (no lock icon, not filled). Move
          `ProtectedBadge` into this row; id `preview-protected` stays.
        - Before a plan exists: a dashed placeholder (`preview-sql-placeholder`) with
          `preview.sql.label`. After: the meta line, the label, then the SQL in a `CodeBlock` whose
          `<pre>` carries id `preview-sql` (max-height 420px, scrolls), then small secondary "Copy
          SQL" and "Download SQL" buttons without icons. Download stays an `Anchor` with a
          `DownloadHandler`, styled as a small button (`lbui-button-link`).
        - `ExecutionResultNote`: a `Banner` (SUCCESS or ERROR) instead of a paragraph; id
          `preview-result` and `data-outcome` stay.
        - `PreviewActionBar`: drop the eye icon on Preview.
        - `PreviewExecutePanel.shownSql()` keeps returning the redacted SQL.
    - Files: `ui/PreviewSqlSection.java`, `ui/PreviewExecutePanel.java`, `ui/PreviewActionBar.java`,
      `ui/ExecutionResultNote.java`, `ui/ProtectedBadge.java`, `liquibase-ui.css`,
      `ui/PreviewExecutePanelTest.java`, `view/promote/PromoteViewTest.java`,
      `view/datafixes/DataFixesViewTest.java`, `view/rollback/RollbackViewTest.java`,
      `view/preview/PreviewViewTest.java`
    - Verify: the five tests read the SQL from the `preview-sql` element's text instead of a
      `TextArea` value and still prove: no execute before preview, redaction, typed confirmation,
      stale-plan drop, result id. New: placeholder visible before and hidden after a preview;
      protected pill visible only for a protected target; result is a success banner on success
      and an error banner on failure. `./mvnw -pl liquibase-ui-app -am test`.

- [x] Task 3: Toasts with an icon, 5 seconds (G9)
    - What: `Toasts.DURATION_MS = 5000`. Each toast shows a leading icon by variant (success:
      check; warning and error: warning sign; contrast/primary: info). Text stays translated by
      the caller. Check the `Notification` content API with the `vaadin` MCP.
    - Files: `ui/Toasts.java`, `ui/ToastsTest.java`, `liquibase-ui.css`
    - Verify: `ToastsTest` asserts the duration, position `BOTTOM_CENTER`, the variant and that the
      icon matches the variant.

### Phase B — Screens

- [x] Task 4: Overview cards and cell sheet (G10, G11)
    - What:
        - Cards: the rank pill sits right after the name in the title; the Protected pill alone in
          the header suffix.
        - Sheet: eyebrow `overview.detail.environment` above the mono id; a bordered 28px close
          button (id `cell-detail-close`, aria label kept); the chip on its own line; the origin
          line; the note (`overview.detail.unavailable` / `.noRow`) when there is no row; otherwise
          a bordered table titled "DATABASECHANGELOG row" with four label/value rows.
        - i18n: add `overview.detail.rowTitle=DATABASECHANGELOG row`,
          `overview.detail.executed=Executed`, `overview.detail.deployment=Deployment`,
          `overview.detail.checksumDatabase=Checksum in the database`,
          `overview.detail.checksumChangelog=Checksum in the changelog`. Remove
          `overview.detail.row` and `overview.detail.checksums` once unused.
    - Files: `view/overview/EnvironmentCards.java`, `view/overview/CellDetail.java`,
      `liquibase-ui.css`, `messages_en.properties`, `view/overview/OverviewViewTest.java`
    - Verify: `OverviewViewTest` checks the four row labels and values for a deployed cell, the
      note for an unavailable and a not-deployed cell, and that the close button hides the sheet.
      Ids `cell-detail-row` / `cell-detail-checksum` move to the matching table rows.

- [x] Task 5: Changelogs (G3, G12, G13)
    - What: put the mode pill (`changelog-<kind>-mode`) in the title row right after the mono
      path; keep the note as the subtitle. Delete button: 28px square, error-tinted border, trash
      icon, id and aria label unchanged. Grid gets `lbui-table--headless`.
    - Files: `view/changelogs/ChangelogCard.java`, `liquibase-ui.css`,
      `view/changelogs/ChangelogsViewTest.java`
    - Verify: `ChangelogsViewTest` and the deletion tests stay green; the mode pill is inside the
      panel title area.

- [x] Task 6: Changeset authoring and Schema tools (G1, G14, G15)
    - What:
        - Authoring: one `Panel` whose title switches between `authoring.step1` and
          `authoring.step2`; 20px body padding; step 1 fields in a two-column auto-fit layout (min
          380px, one column below); Changeset id read-only with a dashed border; id and file
          name mono; the target sentence first in step 2. With no logical database, hide the panel
          and buttons and show only the empty-state paragraph (`authoring-no-database` keeps its
          id). Ids `authoring-step-metadata` and `authoring-step-sql` stay on the step contents.
        - Schema tools: padded panel bodies, intro capped at 80ch, wrapping input rows with the
          G15 widths, Compare and Plan aligned with the inputs' bottom edge.
    - Files: `view/authoring/AuthoringView.java`, `view/authoring/MetadataStep.java`,
      `view/schematools/SchemaDiffPanel.java`, `view/schematools/GenerateChangelogPanel.java`,
      `liquibase-ui.css`, `view/authoring/AuthoringViewTest.java`,
      `view/schematools/SchemaToolsViewTest.java`
    - Verify: both tests green; `AuthoringViewTest` checks the panel title per step and that only
      the empty-state text shows without a logical database.

- [x] Task 7: Promote DDL (G2, G16–G19)
    - What:
        - Target bar: "Promote into" as `lbui-caption`, not an eyebrow.
        - Prefix card: drop the header strip (a plain tinted bordered `Div` or a `Panel` variant
          without a title), 20px padding, eyebrow "Promotable prefix" inside the left column, the
          count in the largest display size, the explanation at 64ch; right column 224px with the
          stacked buttons (Preview, Promote from `placeActionsIn`, Override gate…, Remove
          override). Ids `promote-prefix`, `promote-prefix-count`, `promote-prefix-text` stay.
        - Gate list: headless grid; 26px number column; id with the reason under it; chip and
          actions right-aligned; "View diff" as a small secondary button.
        - Diff dialog: 680px; recorded block red-tinted, current block green-tinted.
        - Tag field at natural width (about 380px).
    - Files: `view/promote/TargetBar.java`, `view/promote/PrefixCard.java`,
      `view/promote/GateList.java`, `view/promote/DiffDialog.java`,
      `view/promote/PromotionTagField.java`, `liquibase-ui.css`,
      `view/promote/PromoteViewTest.java`,
      `view/promote/GateRowsTest.java`
    - Verify: both tests green; `PromoteViewTest` still finds the Preview and Promote buttons in the
      prefix card; the prefix card has no card title; the diff dialog has the two tinted blocks.

- [x] Task 8: Data fixes and Rollback (G2, G3, G20, G21)
    - What:
        - Data fixes: "Target connection" as `lbui-caption`; headless grid; row = top-aligned
          checkbox, then id and meta stacked, chip at the right.
        - Rollback: a bottom-aligned row of `lbui-labelled` groups: "Target connection" toggle,
          "Method" toggle, then the count / tag (380px) / date input. Scope list headless.
    - Files: `view/datafixes/DataFixTargetBar.java`, `view/datafixes/DataFixList.java`,
      `view/rollback/RollbackView.java`, `view/rollback/RollbackTargetInput.java`,
      `view/rollback/RollbackScopeList.java`, `liquibase-ui.css`,
      `view/datafixes/DataFixesViewTest.java`, `view/rollback/RollbackViewTest.java`
    - Verify: both tests green, including selection order and tag suggestions; `RollbackView`
      stays under 250 lines.

- [x] Task 9: Preview & Execute (G2, G22)
    - What: remove the `Panel` around the selectors; a plain wrapping row of two `lbui-labelled`
      groups (Connection, Operation). Ids `preview-connection` and `preview-operation` stay.
    - Files: `view/preview/PreviewView.java`, `liquibase-ui.css`,
      `view/preview/PreviewViewTest.java`
    - Verify: `PreviewViewTest` green.

- [x] Task 10: Connections, Locks and Drift detection (G23–G25)
    - What:
        - Connections: list column 260px; the engine pill next to the form title on the left,
          Test connection and Save at the right.
        - Locks: one row with the summary at the left and a small secondary Refresh (no icon) at
          the right; ids `locks-summary`, `locks-refresh` stay.
        - Drift: intro and inputs directly on the page (no panel); field widths 240 / 260 / 220px;
          "Check drift" filled primary, aligned with the inputs' bottom edge. Extract the input
          row to a part class if `DriftView` would pass 250 lines.
    - Files: `view/connections/ConnectionForm.java` (or its selectors helper), `liquibase-ui.css`,
      `view/locks/LocksView.java`, `view/drift/DriftView.java` (+ extracted part),
      `view/connections/ConnectionsViewTest.java`, `view/locks/LocksViewTest.java`,
      `view/drift/DriftViewTest.java`
    - Verify: the three tests green; ADMIN/OPERATOR visibility on Connections and Locks unchanged.

- [x] Task 11: First launch, Sign in, Setup and Settings (G26–G28)
    - What:
        - First launch: neutral icon tile; 26px step numbers; centered "Recent projects" title and
          links.
        - Sign in and Setup: tinted page background; card max 420px, 32px padding, 20px gaps; a
          brand row with the mark (`docs/brand/mark.svg` copied to `META-INF/resources/brand/`,
          plus a dark variant) beside the bold product name and subtitle;
          `login-setup-complete` as a SUCCESS `Banner`; restyle `LoginForm`'s error through its
          documented parts so it reads as an error banner (check with the `vaadin` MCP; if no hook
          fits, record it as a known difference instead of replacing `LoginForm`).
        - Settings: width class from Task 1 confirmed; vault pill color from Task 1.
    - Files: `view/firstlaunch/FirstLaunchView.java`, `view/firstlaunch/RecentProjectsList.java`,
      `view/login/LoginView.java`, `view/setup/SetupView.java`, `ui/BrandLogo.java` (mark variant),
      `META-INF/resources/brand/mark*.svg`, `liquibase-ui.css`, matching tests
    - Verify: `FirstLaunchViewTest`, `LoginViewTest`, `SetupViewTest`, `SettingsViewTest` green;
      `SecurityConfigurationTest` still allows the brand assets anonymously (the mark is served
      from `/brand/`, like the logo).

### Phase C — Verification

- [x] Task 12: Full build and screenshot review against the prototype (D4)
    - What: `./mvnw clean package`; production JAR smoke test. Seed a throwaway project like v8's
      review (two logical databases × dev/staging/production with production protected, applied
      and pending changesets, one checksum drift, a held lock, a failed changeset, an unreachable
      host, a missing driver, audit rows with an override reason). Capture every screen, the
      Overview sheet and each dialog with Playwright at 1440px in light and dark, plus 1024 and
      768px for the two-column screens. Compare side by side with the prototype and record the
      results in a "Results" section in this file; open gaps go back into the inventory.
    - Files: `docs/v13/PLAN.md` (Results section)
    - Verify: `./mvnw clean package` green; `curl -sI http://127.0.0.1:8080/login` and
      `/styles/liquibase-ui.css` return 200; no console errors; no horizontal page scroll outside
      tables; screenshot set reviewed by the user.
    - Status (2026-12-17): **not yet done.** Build, smoke test, console and overflow checks pass and
      the screenshots are captured; the box stays open for the user's review of the set and for the
      gaps G29–G35, which need a decision. See "Results". Decision (user, 2026-12-17): the gaps
      become Tasks 13–17 below; Task 17 re-checks them and closes this task.

### Phase D — Fix the gaps found in Task 12

Each task starts from the observed state in the gap table above. Same rules as Tasks 1–11: CSS only
in `liquibase-ui.css`, no inline styles, ids unchanged, views under 250 lines, check every styling
hook with the `vaadin` MCP (version 25.3) first.

- [x] Task 13: Authoring step 1 layout (G29)
    - What: step 1 fields in a two-column grid (min 380px, one column below) with the 20px body
      padding, nothing wider than the card. Find why the step container still measures the full card
      width (`margin: 20px; width: auto` from `lbui-panel--roomy` loses to the layout's own width)
      and
      why the `FormLayout` does not split into two columns; fix at the cause, not with a negative
      margin or `overflow: hidden`. Changeset id and file name keep their mono and dashed styling.
    - Files: `view/authoring/MetadataStep.java`, `view/authoring/AuthoringView.java`,
      `liquibase-ui.css`, `view/authoring/AuthoringViewTest.java`
    - Verify: `AuthoringViewTest` green. In the running app, at 1440 and 1024px, every step 1 field
      lies inside the panel (measure the field's right edge against the card's) and the fields form
      two columns at 1440px; one column at 768px. Screenshot `22-authoring` retaken.

- [x] Task 14: Every toast through `Toasts` (G30)
    - What: replace the 14 direct `Notification` constructions with `Toasts.show(text, variant)`,
      keeping each site's variant (success, warning or error) and its translated text. Remove the
      per-class duration constants and `Position` arguments that become unused. Where a site needs a
      toast it can configure further (for example `BackgroundTasks`, which runs under `UI.access`),
      add a small factory method to `Toasts` rather than a second styling path.
    - Files: `ui/Toasts.java`, `ui/BackgroundTasks.java`, `view/drivers/DriversView.java`,
      `view/locks/LocksView.java`, `view/settings/SettingsView.java`,
      `view/promote/PromoteView.java`, `view/schematools/GenerateChangelogPanel.java`,
      `view/datafixes/DataFixesView.java`, `view/firstlaunch/FirstLaunchSteps.java`,
      `view/firstlaunch/FirstLaunchView.java`, `view/connections/Notices.java`,
      `view/authoring/AuthoringResult.java`, `view/rollback/RollbackView.java`,
      `ui/ToastsTest.java`, matching view tests where they read the notification
    - Verify: `./mvnw -pl liquibase-ui-app -am test`. A test (or an architecture check next to
      `AppArchitectureGuardrailTest`) fails if any class outside `ui/Toasts` calls
      `new Notification(` or `Notification.show(`. In the running app the "Copied to the clipboard."
      toast is bottom center with a leading icon.

- [x] Task 15: Button and label polish (G31, G33, G34)
    - What:
        - G31: the Changelogs delete button shows its error-tinted 1px border (override the
          tertiary variant's border at the right specificity, or drop the tertiary variant for this
          button); 28px size, icon, id and aria label unchanged.
        - G33: the Rollback count stepper's label uses the same `lbui-labelled` caption style as
          "Target connection" and "Method"; the three label baselines line up.
        - G34: "Copy SQL" and "Download SQL" are the same small secondary button (same border and
          text color).
    - Files: `liquibase-ui.css`, `view/changelogs/ChangelogCard.java`,
      `view/rollback/RollbackTargetInput.java`, `view/rollback/RollbackView.java`,
      `ui/PreviewSqlSection.java`, `view/changelogs/ChangelogsViewTest.java`,
      `view/rollback/RollbackViewTest.java`, `ui/PreviewExecutePanelTest.java`
    - Verify: the three tests green. In the running app: computed border of
      `#changelog-ddl-delete-…` is not transparent; the Rollback labels share one top edge; Copy SQL
      and Download SQL have equal computed border and color.

- [x] Task 16: Schema tools field rows (G32)
    - What: the inputs in each row share one bottom edge and the Compare / Plan buttons align with
      it, whatever helper text sits under a field. Either move the helper text so it no longer
      changes the field's height (above the input, as Drift detection does) or align the row to the
      input and let the helper text hang below. Keep the G15 widths.
    - Files: `view/schematools/SchemaDiffPanel.java`,
      `view/schematools/GenerateChangelogPanel.java`,
      `liquibase-ui.css`, `view/schematools/SchemaToolsViewTest.java`
    - Verify: `SchemaToolsViewTest` green. In the running app the Reference, Target and Schema
      inputs have the same top and bottom edge, as do Source and Output file, and each button's
      bottom edge equals its row's input bottom edge. Task 14 changes `GenerateChangelogPanel` too,
      so build this task after it.

- [x] Task 17: Re-check and close Task 12 (G35, AC14)
    - What: `./mvnw clean package`; run the production JAR on a fresh throwaway project seeded as in
      Task 12 (steps in "Results"); retake the screens changed by Tasks 13–16 at 1440px light and
      dark (Authoring also at 1024 and 768px); also try to reach the three states Task 12 missed (a
      failed changeset, an audit row with an override reason, the Drivers missing-coordinates Copy
      button) and record what happens. The user compares the full set with the prototype and decides
      G35 (Locks Refresh position, Promote prefix card width, caption gaps): fix as a small task or
      move to "Known differences kept". Update "Results", tick Task 12 and AC14 when the user
      accepts.
    - Files: `docs/v13/PLAN.md`
    - Verify: `./mvnw clean package` green; no console errors; no horizontal page scroll; the user
      has reviewed the retaken screens and answered G35.
    - Status (2026-12-19): **done.** Build, smoke test, console and overflow checks pass and the
      screens were retaken (see "Results (Task 17)"). Decision (user, 2026-12-19): G35 is accepted
      as a known difference (item 4 under "Known differences kept"). Task 12 and AC14 are closed
      with it.

## Results (Task 12, 2026-12-17)

**Build and smoke test**

- `./mvnw clean package`: BUILD SUCCESS, 7 of 7 modules, 2 min 57 s (includes
  `AppArchitectureGuardrailTest` and `StylesheetTokensTest`).
- Production JAR started on throwaway data and workspace folders (the real `~/.liquibase-ui` was not
  touched). `/actuator/health` UP; `/login`, `/styles/liquibase-ui.css` and `/brand/mark.svg` all
  200; no ERROR lines in the application log at startup.
- Browser console over the whole session: no errors or warnings. Only Chrome's verbose note
  "Password field is not contained in a form" on Settings, Connections and Setup.
- Horizontal page scroll: none on any of the 15 screens at 1440px (light and dark) or on 10 screens
  at 1024px and 768px.

**Seeded data.** A throwaway project `orders-service` (Git, branch `master`, 3 uncommitted files)
with two logical databases (`orders`, `billing`) × dev / staging / production (production
protected),
six H2 connections on a local H2 TCP server, 7 DDL and 2 DML changesets in `orders`, and the states
below. Seeding used only the UI (admin, vault, project, environments, connections, Preview &
Execute) plus changelog files, one H2 `UPDATE` for the lock, and deleting a driver jar.

| State                                | Reached | How                                                                        |
|--------------------------------------|---------|----------------------------------------------------------------------------|
| Applied, pending, not deployed       | yes     | dev 6 of 7, staging 4 of 7, production 2 of 7                              |
| Checksum drift                       | yes     | changeset 0004 edited after dev and staging applied it                     |
| Blocked by gate, Drift on target     | yes     | Promote into staging                                                       |
| Held lock                            | yes     | `orders-staging`, held 1 h 36 m by `batch-runner-7`                        |
| Unreachable host                     | yes     | `billing-staging` on port 9999: Unavailable on Overview and Locks          |
| Missing driver                       | yes     | `billing-production` (jar removed): Unavailable, "No matching JDBC driver" |
| Dirty project, "Uncommitted changes" | yes     | confirm dialog on Execute                                                  |
| Audit rows                           | yes     | 10 events (Started / Success) across three connections                     |
| Failed changeset in the matrix       | **no**  | not attempted; needs a changeset that fails when run                       |
| Audit rows with an override reason   | **no**  | no promote override could proceed (the only block was checksum drift)      |
| Drivers "missing coordinates" + Copy | **no**  | not shown after deleting a local jar; cause not investigated               |

**Captured (80 PNGs, `.playwright-mcp/v13/`, gitignored, not durable):** Setup, Sign in
(setup-complete
and failed), First launch, all 15 screens in light and dark at 1440px, 10 screens at 1024 and 768px,
the billing screens (Overview, Connections, Drivers, Locks, Drift), the Overview cell sheet (light
and dark), and the dialogs: New project, Add environment, Uncommitted changes, Promote diff (light
and dark), Release lock, Delete changeset, plus a toast and a failed-preview toast.

**Per gap (G1–G28) as seen in the running app**

| Gap               | Result                                                                                                                                                                                                                                  |
|-------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| G1 page widths    | Met. Settings, Locks, Drift, Preview, Promote, Data fixes, Rollback, Schema tools ≈1080px; Overview, Changelogs, Drivers full width.                                                                                                    |
| G2 captions       | Met. "Promote into" and "Target connection" are sentence-case captions; Rollback and Preview stack a label over each toggle.                                                                                                            |
| G3 headless lists | Met on Changelogs, Gate evaluation, Data fixes and Rollback scope.                                                                                                                                                                      |
| G4 copy buttons   | Met on Rollback row SQL (small secondary "Copy SQL" beside the code). Drivers missing coordinates not reached.                                                                                                                          |
| G5 vault color    | Met. Locked dot and pill are orange (Settings, footer); unlocked is green.                                                                                                                                                              |
| G6 SQL preview    | Met, except G34 (button styles). Protected pill in the heading, dashed placeholder, meta line, grey scrolling block, Copy / Download.                                                                                                   |
| G7 result         | Met. Green banner "Executed. Audit id: …" with a check.                                                                                                                                                                                 |
| G8 Preview button | Met. Text only.                                                                                                                                                                                                                         |
| G9 toasts         | **Partly.** Correct for the 4 `Toasts` call sites; not for the other 14 (G30).                                                                                                                                                          |
| G10, G11          | Met. Rank pill after the name, Protected alone at the right; sheet has eyebrow, mono id, 28px bordered close, chip, origin, 4-row table.                                                                                                |
| G12               | Met. Mode pill right after the folder path.                                                                                                                                                                                             |
| G13               | **Partly.** 28px and trash icon; border not visible (G31).                                                                                                                                                                              |
| G14               | **Not met.** See G29.                                                                                                                                                                                                                   |
| G15               | **Partly.** Widths and padding right; alignment not (G32).                                                                                                                                                                              |
| G16–G19           | Met. Tinted prefix card with a 224px button column, numbered gate rows, bordered "View diff", 680px diff dialog with red / green blocks, tag field at natural width.                                                                    |
| G20               | Met. Checkbox top-aligned, id and meta stacked, chip at the right.                                                                                                                                                                      |
| G21               | **Partly.** See G33.                                                                                                                                                                                                                    |
| G22               | Met. No panel around the selectors; labels above each toggle.                                                                                                                                                                           |
| G23, G24, G25     | Met as written: list column 260px, engine pill beside the form title; Locks summary and small Refresh in one row; Drift inputs on the page with a filled Check drift. Placement of Refresh to be confirmed against the prototype (G35). |
| G26, G27, G28     | Met. Neutral tile and centered Recent projects; brand row with the mark, green setup-complete banner, red "Sign-in failed" banner (through `LoginForm` parts); Settings capped and orange when locked.                                  |

**Dark mode.** All 15 screens plus the diff dialog, the SQL block with the protected pill and the
cell sheet read correctly: tints, chips and the success banner keep their contrast.

**Open questions.** Question 3 is answered by the app itself: `LoginForm`'s error part takes the red
banner styling, so no replacement form and no known difference. Questions 1 and 2 keep their
defaults (ComboBox kept; Audit grid at 70vh).

**Observations outside v13 scope (D8, no change proposed here)**

- Changing the header logical database does not reload the open view; Preview kept listing the
  previous database's connections until a reload. This is the v8 behavior bug, still present.
- A checksum-drifted changeset makes Preview on that environment fail in Liquibase with
  `ValidationFailedException`; the UI shows only "Something went wrong. See the server log for
  details." (a typed `error.<CODE>` message would be clearer).
- The Drivers directory line breaks inside "extensions" for a very long data-dir path.
- At 900px window height the last sidebar entries (First launch, Settings) sit under the vault
  footer; whether the sidebar scrolls was not checked.

**Not verified.** The design artifact returned 403 to an anonymous request, so no screen was
compared pixel for pixel with the prototype; every "Met" above is against this file's gap
inventory. AC14 needs the user's side-by-side review of the screenshot set.

## Results (Task 17, 2026-12-18)

**Build and smoke test**

- `./mvnw clean package`: BUILD SUCCESS, 7 of 7 modules, 3 min 39 s (includes
  `AppArchitectureGuardrailTest` and `StylesheetTokensTest`).
- Production JAR on fresh throwaway data and workspace folders (the real `~/.liquibase-ui` was not
  touched). `/actuator/health` UP; `/login`, `/styles/liquibase-ui.css` and `/brand/mark.svg` all
  200; no ERROR lines in the application log.
- Browser console over every screen below, light and dark: no errors.
- Horizontal page scroll: 0 px on 14 screens at 1440px in light and in dark, and on Authoring at
  1024 and 768px (light; dark at 1024).

**Seeded data.** Throwaway project `orders-service` (Git, branch `master`), logical database
`orders`, environments dev / staging / production (production protected), three H2 connections on a
local H2 TCP server, 4 DDL changesets (0004 is deliberately invalid SQL). Environments were added by
editing `liquibase-ui.yaml` in the scratch project; connections, vault, Preview, Promote and the
override went through the UI.

**Per fix, measured in the running JAR (1440px, light)**

| Gap | Task | Result                                                                                                                                                                                                                                                                  |
|-----|------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| G29 | 13   | Met. Every step 1 field lies inside the card (field right edge 1284 vs card 1305 at 1440; 979 vs 1000 at 1024; 731 vs 752 at 768). Two columns at 1440px, one column at 1024 and 768px.                                                                                |
| G30 | 14   | Met on the toast seen ("SQL copied to the clipboard."): centered (x = 720 of 1440), 8 px from the bottom, check icon. The other 14 call sites were not each triggered; the architecture check in the build covers them.                                                  |
| G31 | 15   | Met. `changelog-ddl-delete-…` is 28×28 with a 1px border `color(srgb 0.858 0.217 0.229 / 0.45)` (not transparent).                                                                                                                                                    |
| G33 | 15   | Met. The three Rollback labels (Target connection, Method, Changesets to roll back) share top = 89 px, 12px, weight 500, same color.                                                                                                                                  |
| G34 | 15   | Met. Copy SQL and Download SQL: same 1px border, same text color, both 28 px tall.                                                                                                                                                                                     |
| G32 | 16   | Met. Reference, Target and Schema inputs: top 278, bottom 298; field and Compare bottom 305. Source and Output file inputs: top 515, bottom 535; field and Plan bottom 542. The helper text sits above the input, so Schema's and Output file's labels sit higher than their neighbours' (as on Drift detection). |

**The three states Task 12 missed**

| State                              | Reached | How / what was seen                                                                                                                                                                                                                                                    |
|------------------------------------|---------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Failed changeset                   | yes     | Execute DDL update on dev: 0001–0003 applied, 0004 failed. Preview & Execute shows the red result banner "The execution did not complete. Preview again before retrying." The Overview matrix shows 0004 as **Pending**, not **Failed** (Liquibase records no row for a failed changeset); the Failed chip appears only in the legend. |
| Audit row with an override reason  | yes     | Edited 0001 after dev applied it (checksum drift), Promote into staging, Override gate with a reason, Promote: the DDL_PROMOTION row (Failed, on 0004) shows "Override reason: …" in its expanded detail.                                                              |
| Drivers missing coordinates + Copy | yes     | Moving the driver jar out of `drivers/` and pressing "Rescan directories" shows the banner with `local:file:h2-2.4.240.jar` and a small secondary "Copy" button beside it. (Task 12 did not rescan; the view reads the last scan.)                                       |

**Captured:** about 50 PNGs in `.playwright-mcp/v13/t17/` (gitignored, not durable): all 14 screens
at 1440px in light and dark, Authoring at 1024 and 768px (light) and 1024px (dark), Preview with the
SQL block, the copied toast, the override dialog and its applied state, the audit row expanded, and
Drivers with the missing-coordinates banner. Not retaken: Setup, Sign in, First launch, the Overview
cell sheet and the other dialogs (unchanged by Tasks 13–16).

**Observations outside v13 scope (D8, no change proposed here)**

- A failed run leaves the Overview cell as Pending, never Failed (see above).
- On Execute and Promote failures the result banner is generic; Promote also shows a second toast
  "Something went wrong. See the server log for details." with nothing in the server log. The
  audit log, in contrast, stores the raw Liquibase / H2 message ("Syntax error in SQL statement …").
- "Test connection" and Preview fail with the same generic toast and no log line when the H2 URL
  cannot be opened (found when a `-baseDir` H2 server rejected the `~` path).
- Carried over from Task 12: the Drivers directory line breaks inside "extensions" for a long path.

**Closed (user, 2026-12-19):** G35 accepted as a known difference; Task 17, Task 12 and AC14 closed.

## Edge cases and risks

| Risk / edge case                                                           | Handling                                                                                                                 |
|----------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------|
| Hiding a grid header removes the column name for screen readers            | Use a hook that hides it visually only if the MCP shows one; otherwise give the grid an `aria-label` with the list title |
| `<pre>` preview loses keyboard focus and scrolling that the `TextArea` had | `tabindex="0"` on the `<pre>` (the prototype does this), `max-height` with `overflow: auto`                              |
| Very long preview SQL in a `<pre>`                                         | Capped at 420px tall, scrolls inside; Download SQL keeps the full text                                                   |
| Secrets in the preview                                                     | Unchanged: `RedactionSanitizer.redact` runs before the text reaches the `CodeBlock`; tests keep asserting redaction      |
| Removing the prefix card's `Panel` breaks `placeActionsIn`                 | The slot stays a `HasComponents`; `PromoteViewTest` asserts the buttons are inside `promote-prefix`                      |
| Width caps leave a wide empty right area at 1920px                         | Intended by the prototype; Overview, Changelogs and Drivers stay full width                                              |
| Stale `liquibase-ui.css.br` / `.gz` after `mvn package` hides CSS edits    | Delete the compressed copies in `target/classes` when a CSS edit does not show (as in docs/v8)                           |
| Views pass the 250-line guardrail                                          | Extract a part class in the same task (Drift, Rollback, Promote are closest)                                             |
| Dark mode: new tints (diff blocks, success banner, captions) lose contrast | Built from the `--lbui-tint-*` aliases and Aura `*-text` colors; Task 12 checks dark mode                                |
| Toast icon changes the notification's accessible text                      | Icon is `aria-hidden`; the text is unchanged                                                                             |

## Test plan

The v7–v12 acceptance criteria stay authoritative; their tests must stay green. v13 adds:

- [x] AC1: Each G1 screen carries its width class; Overview, Changelogs and Drivers have none.
    - Tested in: Task 1 (view tests), Task 12 (screenshots)
- [x] AC2: `Banner` has a SUCCESS kind with role `status`; `CodeBlock` copy is a secondary button
  beside the code.
    - Tested in: Task 1 (`PillBannerTest`, `KeyValueCodeBlockTest`)
- [x] AC3: Before a preview the SQL area is a dashed placeholder; after it the SQL is in a
  `CodeBlock` with id `preview-sql`, redacted, with Copy SQL and Download SQL.
    - Tested in: Task 2 (`PreviewExecutePanelTest` and the four view tests)
- [x] AC4: A protected target shows the tinted "Protected environment" pill in the SQL preview
  heading; an unprotected one does not.
    - Tested in: Task 2
- [x] AC5: The execution result is a success banner on success and an error banner on failure,
  with the audit id.
    - Tested in: Task 2
- [x] AC6: Toasts show 5 s, bottom center, with an icon per variant.
    - Tested in: Task 3 (`ToastsTest`)
- [x] AC7: The Overview cell sheet shows the environment eyebrow, the id, the chip, the origin and
  a four-row DATABASECHANGELOG table (or the note when there is no row).
    - Tested in: Task 4 (`OverviewViewTest`)
- [x] AC8: Changelogs, Gate evaluation, Data fixes and Rollback lists have no visible header row.
    - Tested in: Tasks 5, 7, 8 (class assertion), Task 12 (screenshots)
- [x] AC9: Authoring shows one panel titled per step; without a logical database only the
  empty-state text shows.
    - Tested in: Task 6 (`AuthoringViewTest`)
- [x] AC10: The Promote prefix card has no header strip and holds Preview, Promote and the override
  actions; the diff dialog tints recorded red and current green.
    - Tested in: Task 7 (`PromoteViewTest`)
- [x] AC11: Preview & Execute selectors are not inside a panel; Drift inputs are not inside a panel
  and Check drift is a filled primary button.
    - Tested in: Tasks 9, 10
- [x] AC12: Sign in and Setup show the mark-based brand row; the setup-complete notice is a success
  banner.
    - Tested in: Task 11 (`LoginViewTest`, `SetupViewTest`)
- [x] AC13: No inline styles or literal colors in Java; no view over 250 lines; all `--lbui-*`
  aliases built from Aura properties.
    - Tested in: every task (`AppArchitectureGuardrailTest`, `StylesheetTokensTest`)
- [x] AC14: Side-by-side screenshots of every prototype screen, the sheet and the dialogs match
  in layout, hierarchy and color, in light and dark, with the differences listed under "Known
  differences kept" only.
    - Tested in: Task 12 (user review), Task 17 (retaken screens)
- [x] AC15: Authoring step 1 fits inside its panel, in two columns at 1440px.
    - Tested in: Task 13 (`AuthoringViewTest`, measured in the running app)
- [x] AC16: Every toast is bottom center with an icon and lasts 5 s; no class outside `Toasts`
  builds a `Notification`.
    - Tested in: Task 14 (`ToastsTest`, architecture check)
- [x] AC17: The Changelogs delete button shows its tinted border; the Rollback labels share one
  baseline; Copy SQL and Download SQL look alike; Schema tools inputs and buttons share a bottom
  edge.
    - Tested in: Tasks 15, 16 (view tests, measured in the running app)
- [x] AC18: The user has answered G35 (fix or known difference).
    - Tested in: Task 17

## Open questions

1. **Logical-database selector:** the prototype draws a compact native select (semibold, about
   112px). Keep the filterable `ComboBox` (current, better with many databases) or switch to a
   Vaadin `Select` to match? Default if unanswered: keep the `ComboBox`, restyle its width and
   weight only.
2. **Audit list height:** keep the lazy `Grid` at 70vh, or let it grow with its rows like the
   prototype (`setAllRowsVisible`, fine while the log is capped)? Default: keep 70vh.
3. **Sign-in error:** if `LoginForm` has no styling hook for a banner-like error, accept its own
   error look (default), or replace `LoginForm` with a custom form posting to Spring Security's
   login URL?
    - Answered by Task 11 and confirmed in Task 12: the documented parts give a red banner; no
      replacement form is needed.
